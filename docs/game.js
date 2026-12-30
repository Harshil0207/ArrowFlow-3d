'use strict';
// Each row runs from tail to tip. Occupancy and hit testing share these grid coordinates.
const routes = [
 [[0,0],[4,0],[4,1],[2,1]],
 [[6,1],[6,0],[11,0]],
 [[0,1],[0,3],[2,3],[2,2],[4,2]],
 [[5,0],[5,3],[8,3],[8,2],[10,2]],
 [[9,4],[11,4],[11,1]],
 [[1,4],[0,4],[0,7]],
 [[3,3],[3,5],[1,5],[1,7],[3,7]],
 [[2,6],[4,6],[4,3]],
 [[5,4],[7,4],[7,5],[5,5]],
 [[8,4],[8,6],[5,6],[5,8]],
 [[9,5],[10,5],[10,7],[11,7]],
 [[6,7],[9,7],[9,6]],
 [[1,9],[3,9],[3,8],[0,8],[0,10]],
 [[4,7],[4,10],[1,10]],
 [[6,8],[8,8],[8,10],[5,10]],
 [[9,9],[9,8],[11,8],[11,10],[9,10]]
];
const key=([x,y])=>x+','+y;
function geometry(points,id){
 const cells=[points[0]];
 let dx,dy;
 for(let i=1;i<points.length;i++){
   let [x,y]=points[i-1], [a,b]=points[i];
   dx=Math.sign(a-x);dy=Math.sign(b-y);
   while(x!==a || y!==b) cells.push([x+=dx,y+=dy]);
 }
 const [x,y]=cells.at(-1),ray=[];
 for(let a=x+dx,b=y+dy;a>=0&&b>=0&&a<=11&&b<=10;a+=dx,b+=dy) ray.push(key([a,b]));
 return {id,cells:cells.map(key),ray,x,y,dx,dy,points};
}
const pieces=routes.map(geometry);
const free=(piece,active)=>!active.some(other=>other!==piece&&other.cells.some(c=>piece.ray.includes(c)));
const el=id=>document.getElementById(id);
const board=el('board'),message=el('message'),hint=el('hint');
const quiet=matchMedia('(prefers-reduced-motion: reduce)');
const svg=(tag,attrs,parent)=>{
 const n=document.createElementNS('http://www.w3.org/2000/svg',tag);
 for(const [k,v] of Object.entries(attrs)) n.setAttribute(k,v);
 parent.append(n);return n;
};
let active,lives;
function update(){
 el('count').textContent=active.length+' left';
 el('lives').setAttribute('aria-label',lives+' hearts left');
 el('lives').innerHTML=Array.from({length:3},(_,i)=>'<svg viewBox="0 0 24 24"><path fill="'+(i<lives?'#ff4054':'#dce4f2')+'" d="M12 22 3 13C-4 6 6-2 12 5 18-2 28 6 21 13Z"/></svg>').join('');
 if(!lives||!active.length){
   message.textContent=lives?'Board cleared!':'Out of hearts. Try again.';
   hint.textContent='Play again';
   active.forEach(p=>{p.node.setAttribute('aria-disabled','true');p.node.tabIndex=-1});
   hint.focus({preventScroll:true});
 }
}
const original=hint.innerHTML;
function pick(p){
 if(!lives||!active.includes(p))return;
 active.forEach(a=>a.node.classList.remove('lit'));
 const g=p.node;
 if(!free(p,active)){
   lives--;message.textContent='Blocked! '+lives+' hearts left.';
   g.classList.add('blocked');
   clearTimeout(p.timer);
   p.timer=setTimeout(()=>g.classList.remove('blocked'),400);
   if(!quiet.matches)g.animate([{translate:'0'},{translate:'-4px'},{translate:'4px'},{translate:'0'}],210);
 }else{
   const index=active.indexOf(p);
   active.splice(index,1);
   g.classList.add('gone');g.tabIndex=-1;
   if(document.activeElement===g)active[index%active.length]?.node.focus({preventScroll:true});
   g.setAttribute('aria-hidden','true');
   const line=g.querySelector('.ink'),head=g.lastChild;
   const len=line.getTotalLength(),start=performance.now();
   const exit=p.dx>0?12-p.x:p.dx<0?p.x+1:p.dy>0?11-p.y:p.y+1;
   line.setAttribute('d',line.getAttribute('d')+'l'+[exit*p.dx,exit*p.dy]);
   line.style.strokeDasharray=len+' '+(len+exit+1);
   function fly(now){
     if(!g.isConnected)return;
     const t=quiet.matches?1:Math.min(1,(now-start)/470);
     if(t>=1){g.remove();return}
     const d=t*t*(2-t)*(len+exit);
     line.style.strokeDashoffset=-d;
     head.setAttribute('transform','translate('+[p.dx*d,p.dy*d]+')');
     requestAnimationFrame(fly);
   }
   requestAnimationFrame(fly);
   message.textContent=active.length+' arrows left. Keep going!';
 }
 update();
}
function reset(){
 active=pieces.slice();lives=3;board.replaceChildren();
 hint.innerHTML=original;message.textContent='Tap an arrow to start';
 for(let x=0;x<12;x++)for(let y=0;y<11;y++)
   svg('circle',{cx:x,cy:y,r:.045,fill:'#b2c3e2'},board);
 for(const p of pieces){
   const {id,x,y,dx,dy,points}=p;
   const direction=dx?(dx>0?'right':'left'):(dy>0?'down':'up');
   const g=p.node=svg('g',{role:'button',tabindex:0,'aria-label':'Arrow '+(id+1)+', '+direction},board);
   const d='M'+points.join('L');
   svg('path',{d,fill:'none',class:'hit',stroke:'transparent','stroke-width':.93,'stroke-linecap':'round'},g);
   svg('path',{d,class:'ink',fill:'none',stroke:'currentColor','stroke-width':.17,'stroke-linejoin':'round','stroke-linecap':'round'},g);
   const a=x-.28*dx,b=y-.28*dy;
   svg('path',{fill:'currentColor',d:'M'+[x+.34*dx,y+.34*dy]+'L'+[a+.3*dy,b-.3*dx]+'L'+[a-.3*dy,b+.3*dx]+'Z'},g);
   g.onclick=()=>pick(p);
   g.onkeydown=e=>{if(['Enter',' '].includes(e.key)){e.preventDefault();if(!e.repeat)pick(p)}};
 }
 pieces[1].node.classList.add('lit');update();
}
function suggest(){
 if(!lives||!active.length)reset();
 const p=active.find(a=>free(a,active));
 active.forEach(a=>a.node.classList.toggle('lit',a===p));
 message.textContent='Blue arrow '+(p.id+1)+' has a clear exit.';
 p.node.focus({preventScroll:true});
}
el('reset').onclick=reset;
hint.onclick=()=>!lives||!active.length?reset():suggest();
document.querySelectorAll('[data-play]').forEach(link=>link.addEventListener('click',e=>{
 e.preventDefault();el('puzzle').scrollIntoView({block:'center'});suggest();
}));
reset();