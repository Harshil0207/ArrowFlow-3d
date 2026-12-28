// Original short mono game effects. Regenerate from the project root with node tools/feedback.cjs.
const fs = require('node:fs')
const rate = 24000
const tau = Math.PI * 2
let seed = 21
function render(name, ms, sample) {
  const n = rate * ms / 1000
  const wav = Buffer.alloc(44 + n * 2)
  wav.write('RIFF', 0)
  wav.writeUInt32LE(wav.length - 8, 4)
  wav.write('WAVEfmt ', 8)
  wav.writeUInt32LE(16, 16)
  wav.writeUInt16LE(1, 20)
  wav.writeUInt16LE(1, 22)
  wav.writeUInt32LE(rate, 24)
  wav.writeUInt32LE(rate * 2, 28)
  wav.writeUInt16LE(2, 32)
  wav.writeUInt16LE(16, 34)
  wav.write('data', 36)
  wav.writeUInt32LE(n * 2, 40)
  let air = 0
  for (let i=0; i<n; i++) {
    seed = (Math.imul(1664525, seed) + 1013904223) >>> 0
    air = .78 * air + .22 * (seed / 2147483648 - 1)
    const u = i/(n-1)
    const envelope = Math.min(1,i/110) * (1-u)**2
    wav.writeInt16LE(Math.round(14600 * envelope * sample(i/rate,u,air)),44+2*i)
  }
  fs.writeFileSync('app/src/main/res/raw/'+name+'.wav',wav)
}
const wave = (t,f)=>Math.sin(tau*t*f)
render('glide',185,(t,u,a)=>Math.sin(Math.PI*u)*(.42*wave(t,430+320*u)+1.5*a))
render('knock',149,(t,u,a)=>.75*wave(t,235-86*u)+.32*wave(t,480-160*u)+.35*a)
render('spark',310,(t,u)=>.53*wave(t,960+35*u)+.21*wave(t,1495))
render('rewind',148,(t,u,a)=>.48*wave(t,740-245*u)+.5*a)
render('reward',370,(t,u)=>.43*wave(t,1180)+.28*wave(t,1192)+.16*wave(t,1875))
render('bloom',610,(t,u,a)=>.4*wave(t,580+20*u)+.29*wave(t,870)+.2*wave(t,1746)+.24*a)