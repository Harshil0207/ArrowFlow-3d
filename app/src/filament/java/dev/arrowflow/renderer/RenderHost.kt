package dev.arrowflow.renderer

import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.android.filament.*
import com.google.android.filament.gltfio.*
import java.nio.ByteBuffer
import dev.arrowflow.feature.PlayFrame
import dev.arrowflow.domain.GraphicsQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

private class Prepared(scene: BoardScene, live: Boolean) {
    val groups = if (live) scene.parts.filter { it.id!=null }.groupBy { it.finish }.values
        .map { ArrowBatch(scene,it) } else emptyList()
    // gltfio supplies one shared shader instance per finish. Live streams replace
    // the representative mesh immediately, before the first frame.
    private val parts = if (live) listOf(scene.parts.first()) + groups.map { it.parts.first() }
        else scene.batches().mapIndexed { i,part -> if (i==0) part else part.copy(id=i) }
    val binary = BoardScene(scene.board,parts).glb(live)
}

@Composable fun RenderHost(scene: BoardScene, modifier: Modifier, tilt: Float) {
    val manager = LocalContext.current.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    var fallback by remember { mutableStateOf(manager.deviceConfigurationInfo.reqGlEsVersion < 0x30000) }
    if (fallback) {
        PortableView(scene,modifier,tilt)
        return
    }
    val meter = LocalMeter.current
    val playback=LocalPlayback.current
    val quality=effectiveQuality()
    val prepared by key(scene,playback) {
        produceState<Prepared?>(null) {
            value = withContext(Dispatchers.Default) { Prepared(scene,playback!=null) }
        }
    }
    val data = prepared ?: return
    val frame=LocalPlayFrame.current
    val session = remember(data,meter,playback) { RenderSession(scene,data,quality,meter,playback) { fallback = true } }
    SideEffect { session.configure(quality); session.setAngle(tilt); session.update(frame) }
    LifecycleResumeEffect(session) {
        session.resume()
        onPauseOrDispose { session.pause() }
    }
    DisposableEffect(session) { onDispose { session.close() } }
    key(session) { AndroidView(modifier = modifier, factory = { context ->
        TextureView(context).apply { surfaceTextureListener = session }
    }, onRelease = { it.surfaceTextureListener = null; session.close() }) }
}

private class RenderSession(
    val snapshot: BoardScene, val data: Prepared, var quality: GraphicsQuality, val meter: FrameMeter?, val playback: Playback?, val fallback: () -> Unit
) : TextureView.SurfaceTextureListener, Choreographer.FrameCallback {
    private var studio: Studio? = null
    private var surface: Surface? = null
    private var running = false
    private var closed = false
    private val clock = Choreographer.getInstance()
    private var width = 0
    private var height = 0
    private var frames = 0
    private var tilt = if (snapshot.board.depth > 1) .62f else .19f

    private var frame: PlayFrame?=null
    fun configure(next: GraphicsQuality) {
        if (closed || next==quality) return
        quality=next
        guarded { studio?.configure(next); attach() }
    }
    fun update(value: PlayFrame?) {
        if (closed || frame===value) return
        frame=value
        if (running && surface!=null && studio!=null) {
            if (frames<=0) clock.postFrameCallback(this)
            frames=if (value?.action!=null && value.fraction<1f) 1 else 2
        }
    }

    fun setAngle(value: Float) {
        if (value == tilt || closed) return
        tilt = value
        guarded { attach() }
    }

    private inline fun guarded(block: () -> Unit) {
        try { block() } catch (e: LinkageError) { fail(e) } catch (e: RuntimeException) { fail(e) }
    }
    private fun fail(e: Throwable) {
        Log.e("ArrowFlow","Filament unavailable, using GLES",e)
        close()
        fallback()
    }
    fun resume() {
        if (closed) return
        running = true
        guarded { attach() }
    }
    private fun attach() {
        val target = surface ?: return
        if (!running || !target.isValid || width<=0 || height<=0) return
        if (studio == null) {
            Gltfio.init()
            studio = Studio(Engine.create())
            studio!!.load(data,quality)
        }
        studio!!.connect(target,snapshot,width,height,tilt)
        frames = 4
        clock.removeFrameCallback(this)
        clock.postFrameCallback(this)
    }
    override fun doFrame(nanos: Long) {
        if (!running || surface == null || frames <= 0) return
        guarded {
            if (studio?.render(nanos,frame) == true) {
                playback?.submitted(frame)
                if (meter?.submitted("Filament") != true) frames--
            }
            if (frames>0) clock.postFrameCallback(this)
        }
    }
    fun pause() {
        running = false
        clock.removeFrameCallback(this)
        studio?.detach()
        if (quality==GraphicsQuality.Economy) {
            studio?.close()
            studio=null
        }
    }
    fun close() {
        if (closed) return
        closed = true
        pause()
        studio?.close()
        studio = null
        surface?.release()
        surface = null
    }
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        if (closed) return
        surface = Surface(texture)
        onSurfaceTextureSizeChanged(texture,w,h)
    }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) {
        width = w
        height = h
        guarded { attach() }
    }
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        clock.removeFrameCallback(this)
        studio?.detach()
        surface?.release()
        surface = null
        return true
    }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}

private class Studio(val engine: Engine) {
    private val entities = EntityManager.get()
    private val cameraId = entities.create()
    private val sun = entities.create()
    private val camera = engine.createCamera(cameraId)
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val renderer = engine.createRenderer()
    private val materials = UbershaderProvider(engine)
    private val loader = AssetLoader(engine,materials,entities)
    private val resources = ResourceLoader(engine)
    private var model: FilamentAsset? = null
    private var swap: SwapChain? = null
    private var reflections: Texture? = null
    private var environment: IndirectLight? = null

    private val actors=mutableListOf<LiveArrow>()
    private var applied: PlayFrame?=null
    fun load(data: Prepared, quality: GraphicsQuality) {
        val low=quality==GraphicsQuality.Economy
        val asset = requireNotNull(loader.createAsset(data.binary.duplicate()))
        model = asset
        resources.loadResources(asset)
        data.groups.forEach { batch ->
            actors.add(LiveArrow(engine,batch,asset.getFirstEntityByName("Arrow_${batch.parts.first().id}")))
        }
        asset.releaseSourceData()
        scene.addEntities(asset.entities)
        val rm = engine.renderableManager
        for (id in asset.renderableEntities) {
            val instance = rm.getInstance(id)
            rm.setCastShadows(instance,true)
            rm.setReceiveShadows(instance,true)
        }
        view.setScene(scene)
        view.setCamera(camera)
        configure(quality)
        camera.setExposure(16f,1f/125f,100f)
        renderer.setClearOptions(Renderer.ClearOptions().apply {
            clear = true
            clearColor = floatArrayOf(.84f,.88f,.93f,1f)
        })
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .direction(.36f,-.48f,-1f).color(1f,.975f,.94f).intensity(80000f)
            .castShadows(true).shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = if (low) 512 else 1024
            }).build(engine,sun)
        scene.addEntity(sun)
        val texture = studioMap(engine)
        reflections = texture
        environment = IndirectLight.Builder().reflections(texture)
            .irradiance(1,floatArrayOf(.52f,.57f,.65f)).intensity(32000f).build(engine)
        scene.setIndirectLight(environment)
    }

    fun configure(quality: GraphicsQuality) {
        val low=quality==GraphicsQuality.Economy
        val high=quality==GraphicsQuality.High
        view.setShadowType(if (high) View.ShadowType.DPCF else View.ShadowType.PCF)
        view.setAmbientOcclusionOptions(View.AmbientOcclusionOptions().apply {
            enabled = !low
            radius = .42f
            resolution = .5f
            intensity = 1.2f
        })
        view.setDynamicResolutionOptions(View.DynamicResolutionOptions().apply {
            enabled = !high
            homogeneousScaling = true
            minScale = if (low) .65f else .8f
            maxScale = if (low) .8f else 1f
        })
    }

    fun connect(target: Surface, snapshot: BoardScene, w: Int, h: Int, tilt: Float) {
        if (swap == null) swap = engine.createSwapChain(target)
        view.setViewport(Viewport(0,0,w,h))
        val fit = snapshot.board.fit(w.toFloat()/h,tilt)
        val x = fit.halfW.toDouble()
        val y = fit.halfH.toDouble()
        val eye = fit.eye
        val distance = 4.0*(x+y+snapshot.board.depth)
        camera.setProjection(Camera.Projection.ORTHO,-x,x,-y,y,.1,2*distance)
        camera.lookAt(eye.x*distance,eye.y*distance,eye.z*distance,0.0,0.0,0.0,0.0,1.0,0.0)
    }

    fun render(nanos: Long, frame: PlayFrame?): Boolean {
        val target = swap ?: return false
        if (frame!=null && frame!==applied) {
            actors.forEach { it.update(frame,applied) }
            applied=frame
        }
        if (!renderer.beginFrame(target,nanos)) return false
        try { renderer.render(view) } finally { renderer.endFrame() }
        return true
    }

    fun detach() {
        swap?.let { engine.destroySwapChain(it); engine.flushAndWait() }
        swap = null
    }

    fun close() {
        detach()
        engine.destroyView(view)
        engine.destroyRenderer(renderer)
        engine.destroyScene(scene)
        model?.let { loader.destroyAsset(it) }
        actors.forEach { it.close() }
        resources.destroy()
        loader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        environment?.let { engine.destroyIndirectLight(it) }
        reflections?.let { engine.destroyTexture(it) }
        engine.destroyEntity(sun)
        entities.destroy(sun)
        engine.destroyCameraComponent(cameraId)
        entities.destroy(cameraId)
        engine.destroy()
    }
}

/** Linear studio cards, progressively softened for rougher material samples. */
private fun studioMap(engine: Engine): Texture {
    val texture = Texture.Builder().width(32).height(32).levels(6)
        .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
        .sampler(Texture.Sampler.SAMPLER_CUBEMAP).format(Texture.InternalFormat.RGBA8).build(engine)
    // Upload the six base faces once. The driver filters the roughness mip chain.
    run {
        val size = 32
        val pixels = ByteBuffer.allocateDirect(6*size*size*4)
        for (face in 0..5) for (y in 0 until size) for (x in 0 until size) {
            val u = (x+.5f)/size
            val v = (y+.5f)/size
            val light = when {
                face==5 -> 30
                abs(u-.4f)<.15f && v in .12f.. .88f -> 246
                face==4 -> 135
                else -> 66
            }
            val tone = light.toByte()
            pixels.put(tone).put(tone).put(tone).put(255.toByte())
        }
        pixels.flip()
        texture.setImage(engine,0,0,0,0,size,size,6,
            Texture.PixelBufferDescriptor(pixels,Texture.Format.RGBA,Texture.Type.UBYTE))
        texture.generateMipmaps(engine)
    }
    return texture
}
