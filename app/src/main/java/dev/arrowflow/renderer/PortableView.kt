package dev.arrowflow.renderer

import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

@Composable fun PortableView(scene: BoardScene, modifier: Modifier, tilt: Float) {
    val context = LocalContext.current
    val meter = LocalMeter.current
    val playback = LocalPlayback.current
    val frame = LocalPlayFrame.current
    val economy = effectiveQuality() == dev.arrowflow.domain.GraphicsQuality.Economy
    val update = remember { Update(frame) }
    val angle = remember { Tilt(tilt) }
    val surface = remember(context,meter,scene,playback) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8,8,8,8,16,0)
            setRenderer(PortableRenderer(scene,meter,angle,playback,update) { requestRender() })
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    SideEffect {
        if (angle.value != tilt || update.frame !== frame || update.economy != economy) {
            update.economy = economy
            update.frame = frame
            angle.value = tilt
            surface.requestRender()
        }
    }
    LifecycleResumeEffect(surface) {
        surface.onResume()
        surface.requestRender()
        onPauseOrDispose { surface.onPause() }
    }
    key(surface) { AndroidView(factory = { surface }, modifier = modifier) }
}

private const val VERTEX = """
attribute vec3 aPosition;
attribute vec3 aNormal;
uniform vec3 rightAxis, upAxis, depthAxis;
uniform vec3 offset;
varying mediump vec3 normal, world;
void main() {
    normal = aNormal;
    world = aPosition;
    vec3 p = aPosition;
    if (offset.z > 0.0) {
        p.xy += offset.xy + vec2(.22,-.32)*min(p.z,.5);
        p.z = offset.z;
    }
    gl_Position = vec4(dot(p,rightAxis), dot(p,upAxis), dot(p,depthAxis),1.);
}
"""
private const val PIXEL = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying mediump vec3 normal, world;
uniform vec3 albedo, eye;
uniform float roughness, metallic, shadow, board;
void main() {
    if (shadow > 0.) { gl_FragColor=vec4(.04,.06,.11,shadow); return; }
    vec3 n=normalize(normal);
    vec3 l=normalize(vec3(-.45,.63,1.));
    vec3 h=normalize(eye+l);
    float nl=max(dot(n,l),0.);
    float nh=max(dot(n,h),0.);
    vec3 f0=mix(vec3(.04),albedo,metallic);
    vec3 r=reflect(-eye,n);
    float strip=smoothstep(.65,.99,abs(r.y))*.6+smoothstep(.75,1.,abs(r.x))*.35;
    float sheen=pow(nh,mix(128.,15.,roughness));
    vec3 c=albedo*(.33+.75*nl)*(.86+.14*n.z)+f0*(strip+sheen*1.6);
    if(board>.5) {
        float grain=fract(sin(dot(floor(world.xy*110.),vec2(12.9898,78.233)))*43758.545);
        c += (grain-.5)*.026;
        c *= 1.+.045*clamp(world.y*.12,-1.,1.);
    }
    gl_FragColor=vec4(pow(max(c,vec3(.0)),vec3(.4545)),1.);
}
"""

private class Update(@Volatile var frame: dev.arrowflow.feature.PlayFrame?, @Volatile var economy: Boolean=false)
private class Tilt(@Volatile var value: Float)
private class PortableRenderer(val scene: BoardScene, val meter: FrameMeter?, val angle: Tilt, val playback: Playback?, val update: Update, val next: () -> Unit) : GLSurfaceView.Renderer {
    private var program = 0
    private var aspect = 1f
    private val batches by lazy { if (playback==null) scene.batches() else scene.parts }
    private val motions by lazy { batches.map { if (it.id==null) null else ArrowMotion(scene.board,it) } }
    private val changed by lazy { BooleanArray(batches.size) }
    private val scratch by lazy {
        ByteBuffer.allocateDirect(batches.maxOf { it.mesh.vertices.size }*24).order(ByteOrder.nativeOrder())
    }
    private val buffers by lazy { IntArray(batches.size * 2) }
    private val uniforms = mutableMapOf<String,Int>()
    private fun uniform(key: String) = uniforms.getOrPut(key) { glGetUniformLocation(program,key) }
    private fun vector(name: String, v: V) = glUniform3f(uniform(name),v.x,v.y,v.z)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        uniforms.clear()
        program = glCreateProgram()
        for ((type,source) in listOf(GL_VERTEX_SHADER to VERTEX,GL_FRAGMENT_SHADER to PIXEL)) {
            val shader = glCreateShader(type)
            glShaderSource(shader,source)
            glCompileShader(shader)
            glAttachShader(program,shader)
            glDeleteShader(shader)
        }
        glBindAttribLocation(program,0,"aPosition")
        glBindAttribLocation(program,1,"aNormal")
        glLinkProgram(program)
        val result = IntArray(1)
        glGetProgramiv(program,GL_LINK_STATUS,result,0)
        if (result[0]==0) {
            Log.e("ArrowGL",glGetProgramInfoLog(program))
            program = 0
            return
        }
        glGenBuffers(buffers.size,buffers,0)
        batches.forEachIndexed { i, part ->
            val mesh = part.mesh
            val data = ByteBuffer.allocateDirect(mesh.vertices.size*24).order(ByteOrder.nativeOrder())
            mesh.vertices.forEachIndexed { j, v ->
                val n = mesh.normals[j]
                data.putFloat(v.x).putFloat(v.y).putFloat(v.z)
                data.putFloat(n.x).putFloat(n.y).putFloat(n.z)
            }
            data.flip()
            glBindBuffer(GL_ARRAY_BUFFER,buffers[2*i])
            glBufferData(GL_ARRAY_BUFFER,data.remaining(),data,GL_STATIC_DRAW)
            val indices = ByteBuffer.allocateDirect(mesh.indices.size*2).order(ByteOrder.nativeOrder())
            mesh.indices.forEach { indices.putShort(it.toShort()) }
            indices.flip()
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,buffers[2*i+1])
            glBufferData(GL_ELEMENT_ARRAY_BUFFER,indices.remaining(),indices,GL_STATIC_DRAW)
        }
    }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        aspect = w.coerceAtLeast(1).toFloat()/h.coerceAtLeast(1)
        glViewport(0,0,w,h)
    }
    override fun onDrawFrame(gl: GL10?) {
        glClearColor(.926f,.943f,.969f,1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        if (program == 0) return
        glUseProgram(program)
        val camera = scene.board.fit(aspect,angle.value)
        vector("rightAxis",camera.right*(1/camera.halfW))
        vector("upAxis",camera.vertical*(1/camera.halfH))
        vector("depthAxis",camera.eye*(-.01f))
        vector("eye",camera.eye)
        glEnable(GL_DEPTH_TEST)
        glEnable(GL_CULL_FACE)
        glEnableVertexAttribArray(0)
        glEnableVertexAttribArray(1)
        val frame=update.frame
        val poses=frame?.let { current -> motions.map { it?.pose(current) } }
        if (poses!=null) for ((i,pose) in poses.withIndex()) {
            if (pose==null || pose.hidden || (pose.vertices==null && !changed[i])) continue
            val mesh=batches[i].mesh
            scratch.clear()
            (pose.vertices ?: mesh.vertices).forEachIndexed { j,v ->
                val n=mesh.normals[j]
                scratch.putFloat(v.x).putFloat(v.y).putFloat(v.z)
                scratch.putFloat(n.x).putFloat(n.y).putFloat(n.z)
            }
            scratch.flip()
            glBindBuffer(GL_ARRAY_BUFFER,buffers[2*i])
            glBufferSubData(GL_ARRAY_BUFFER,0,scratch.remaining(),scratch)
            changed[i]=pose.vertices!=null
        }
        fun draw(i: Int) {
            if (poses?.get(i)?.hidden==true) return
            val part = batches[i]
            glBindBuffer(GL_ARRAY_BUFFER,buffers[2*i])
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,buffers[2*i+1])
            glVertexAttribPointer(0,3,GL_FLOAT,false,24,0)
            glVertexAttribPointer(1,3,GL_FLOAT,false,24,12)
            glDrawElements(GL_TRIANGLES,part.mesh.indices.size,GL_UNSIGNED_SHORT,0)
        }
        fun solid(i: Int) {
            val finish = batches[i].finish
            vector("albedo",poses?.get(i)?.color ?: finish.rgb)
            glUniform1f(uniform("metallic"),finish.metal)
            glUniform1f(uniform("roughness"),finish.rough)
            glUniform1f(uniform("board"),if(i==0) 1f else 0f)
            glUniform1f(uniform("shadow"),0f)
            glUniform3f(uniform("offset"),0f,0f,0f)
            draw(i)
        }
        solid(0)
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA)
        glDepthMask(false)
        val economy = update.economy
        for (k in (if (economy) 4 else 0)..4) {
            val dx = when(k) { 0 -> -.055f; 1 -> .055f; else -> 0f }
            val dy = when(k) { 2 -> -.055f; 3 -> .055f; else -> 0f }
            glUniform3f(uniform("offset"),dx,dy,.012f)
            glUniform1f(uniform("shadow"),if (economy) .38f else .092f)
            for (i in 1 until batches.size) draw(i)
        }
        glDepthMask(true)
        glDisable(GL_BLEND)
        for (i in 1 until batches.size) solid(i)
        playback?.submitted(frame)
        if (meter?.submitted("GLES")==true) next()
    }
}
