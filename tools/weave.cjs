// Offline authoring. Build in escape order, so every ray crosses only earlier paths.
const fs=require('node:fs')
const dir='app/src/main/resources/arrowflow/'
const masks=Object.fromEntries(fs.readFileSync(dir+'milestones.af','utf8').trim().split(/\r?\n/).map(line=>{let [n,,s]=line.split('|');return [n,s.split('/')]}))
const shapes=fs.readFileSync('tools/silhouettes.txt','utf8').trim().split(/\r?\n/).map(line=>line.split('|'))
function generate(n,shape){
 const advanced=!!shape
 const chapter2=n>100
 const baseline=n<=200?38+(n-100)*.23:61+(n-200)*.25
 let seed=n*728239
 const rand=()=>((seed=Math.imul(seed,1664525)+1013904223>>>0)/4294967296)
 const count=chapter2?Math.round(n<=200?65+(n-100)*.31:96+(n-200)*.30):({1:9,2:12,3:14,4:16,5:36,6:40,7:28,8:44,9:54})[n]||Math.round(54+(n-9)*.12)
 const target=advanced?Math.round(chapter2?baseline+4:22+(n-15)*.24):Math.round(({1:5,2:6,3:7,4:8,5:12,6:14,7:12,8:16,9:17})[n]||17+(n-9)*.23)
 const mask=advanced?shape.split('/'):masks[n]
 if(advanced && mask.some(row=>row.length!==mask[0].length))throw Error('Uneven mask '+n)
 const intricate=advanced && [255,285,295].includes(n)
 const area=count*(intricate?(n===295?23:20):chapter2?16+(n-100)*.012:7+n*.099)
 let w=Math.round(Math.sqrt(area*.8)),h=Math.round(area/w)
 if(mask){
  const pitch=Math.sqrt(area/mask.join('').replaceAll('.','').length)
  w=Math.round(pitch*mask[0].length);h=Math.round(pitch*mask.length)
 }
 if(n==6){w=29;h=24}
 if(n==5){w=15;h=18}
 if(n==7){w=12;h=16}
 if(n==9){w=18;h=23}
 const stride=w+2,N=stride*(h+2),dirs=[1,stride,-1,-stride],cells=[]
 for(let y=0;y<h;y++)for(let x=0;x<w;x++){
  if(n===6){
   const a=Math.abs(x-14),b=y
   if(b>23-a*.99 || (b<8 && (a-7)**2+(b-8)**2>65))continue
  }else if(mask&&mask[Math.floor(y*mask.length/h)][Math.floor(x*mask[0].length/w)]=='.')continue
  cells.push((y+1)*stride+x+1)
 }
 let best,loss=Infinity
 for(let trial=0;trial<(advanced?(intricate?1650:480):160);trial++){
  const grid=new Int16Array(N),out=[]
  const owner=intricate?new Int16Array(N):null
  for(let c of cells)grid[c]=-1
  let peak=0,free=cells.length,starts=0,turns=0,edges=0
  const openings=n<=3?2:n<7?4:n<15?3:n<27?2:1
  for(let i=0;i<count;i++){
   let value=-1,tip,delta,depth
   // Scan inward from each edge to the first unclaimed cell.
   for(let d of dirs){
    const horizontal=Math.abs(d)==1
    for(let j=1;j<=(horizontal?h:w);j++){
     let c=horizontal?j*stride+(d>0?w:1):j+stride*(d>0?h:1),m=0
     while(c>stride&&c<N-stride&&c%stride&&c%stride<=w&&grid[c]>=0){m=Math.max(m,grid[c]);c-=d}
     if(grid[c]!=-1||grid[c-d]!=-1||(!m&&starts>=openings)||m>=target)continue
     // The free tutorial hint points up and unlocks the second route.
     if(n===1 && ((i===0 && d!==-stride) || (i===1 && !m)))continue
     let score=rand()+(advanced?.35:.16)*(m===peak)+(advanced?1.2:.75)*(m===peak&&peak<target*(i+1)/count)
     if(advanced && trial>=320) score+=m*.32
     if(score>value){value=score;tip=c;delta=d;depth=m+1}
    }
   }
   if(value<0)break
   if(intricate){
    // Count distinct earlier paths along the escape ray, not just occupied cells.
    const blocking=new Set()
    for(let c=tip+delta;c>stride&&c<N-stride&&c%stride&&c%stride<=w;c+=delta)
      if(owner[c])blocking.add(owner[c])
    edges+=blocking.size
   }
   if(depth===1)starts++
   peak=Math.max(peak,depth)
   let path=[tip,tip-delta],c=tip-delta,last=-delta
   grid[tip]=grid[c]=depth
   const len=Math.min(free-2*(count-i-1),Math.max(2,Math.floor((free/(count-i))*(.16+rand()*1.45)*(advanced && trial>=320 && i<target*.8?(trial>=480?.38:.58):1))))
   while(path.length<len){
    let next=0,high=-1
    for(let d of dirs)if(grid[c+d]===-1){
      let score=rand()+(last===d?(advanced?.18:.34):0)
      if(score>high){high=score;next=d}
    }
    if(!next)break
    if(next!==last)turns++
    last=next;c+=next;grid[c]=depth;path.push(c)
   }
   if(intricate)for(const cell of path)owner[cell]=i+1
   free-=path.length
   out.push(path.reverse().filter((c,j,a)=>!j||j===a.length-1||a[j-1]+a[j+1]!==2*c).map(c=>(c%stride-1)+','+(Math.floor(c/stride)-1)).join(';'))
  }
  if(out.length!==count)continue
  if(n===1) [out[0],out[1]]=[out[1],out[0]]
  let cost=4*Math.abs(peak-target)+free/cells.length*35+Math.abs(turns/count-(2.2+n*.024))
  if(advanced)cost+=.45*Math.abs(turns/count-4)
  if(intricate){
   const length=2*(cells.length-free-count)
   const rating=count*1.35+peak*1.7+turns*.22+length*.036+
     9*(length+count)/((2*w-1)*(2*h-1))+2.2*edges/count+8*(1-starts/count)
   const goal={255:520,285:573,295:590}[n]
   cost+=8*Math.abs(peak-target)+Math.abs(rating-goal)*.7
  }
  if(cost<loss){loss=cost;best=[n,w,h,peak,starts,...out].join('|')}
 }
 if(!best)throw Error('No puzzle '+n)
 return best
}
const book=Array.from({length:99},(_,i)=>generate(i+1))
fs.writeFileSync(dir+'woven.af',book.join('\n')+'\n')
const gallery=shapes.map(([id,name,shape])=>{
 const record=generate(Number(id),shape)
 const [n,w,h,d,k,...paths]=record.split('|')
 console.log(n,name,w,h,d,k,paths.length)
 return name+'|'+shape+'|'+record
})
fs.writeFileSync(dir+'silhouettes.af',gallery.join('\n')+'\n')