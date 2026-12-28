// Run from the project root after the inspectionGallery unit test.
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import assert from 'node:assert/strict'
import { inflateSync } from 'node:zlib'

const out = 'art/blender/inspection'
mkdirSync(out, {recursive:true})
for (const id of [1,2,3,15]) {
  const file = readFileSync('app/build/inspection/level-'+id+'.glb')
  assert.equal(file.readUInt32LE(0), 0x46546c67)
  assert.equal(file.readUInt32LE(4), 2)
  assert.equal(file.readUInt32LE(8), file.length)
  const end = 20+file.readUInt32LE(12)
  const doc = JSON.parse(file.toString('utf8',20,end))
  const bin = file.subarray(end+8)
  assert.equal(bin.length, doc.buffers[0].byteLength)
  for (const view of doc.bufferViews) {
    assert.equal(view.byteOffset%4,0)
    assert(view.byteLength+view.byteOffset<=bin.length)
  }
  for (const mesh of doc.meshes) {
    const p = mesh.primitives[0]
    const pos = doc.accessors[p.attributes.POSITION]
    assert.equal(doc.accessors[p.attributes.NORMAL].count,pos.count)
    const index = doc.accessors[p.indices]
    const base = doc.bufferViews[index.bufferView].byteOffset
    assert.equal(index.count%3,0)
    for (let i=0;i<index.count;i++) assert(bin.readUInt32LE(base+4*i)<pos.count)
    assert(doc.materials[p.material])
  }
  const image = doc.bufferViews[doc.images[0].bufferView]
  const png = bin.subarray(image.byteOffset,image.byteOffset+image.byteLength)
  assert.equal(inflateSync(png.subarray(41,41+png.readUInt32BE(33))).length,64*193)
  writeFileSync(out+'/level-'+id+'.glb',file)
  if(id===1) {
    writeFileSync(out+'/porcelain.png',png)
    writeFileSync(out+'/materials.json', JSON.stringify(doc.materials,null,2))
  }
  console.log('Verified',id,doc.nodes.length,'nodes',file.length,'bytes')
}