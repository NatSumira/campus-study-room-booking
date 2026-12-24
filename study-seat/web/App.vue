<script setup>
import {ref,computed,onMounted,onUnmounted} from 'vue'
import {BookOpen, Clock3, CalendarDays, LogOut, ArrowRight, MapPin, Check, Armchair, RefreshCw, X, Plus, SunMedium, Info} from 'lucide-vue-next'
const me=ref(), username=ref(''), password=ref(''), registering=ref(false), page=ref('rooms')
const day=ref(''), slot=ref(''), roomId=ref(), seat=ref(), rooms=ref([]), records=ref([])
const busy=ref(false), notice=ref(''), error=ref(false), adding=ref(false)
const form=ref({name:'',location:'',capacity:24})
let csrf='', timer, toastTimer, sequence=0
const pad=n=>String(n).padStart(2,'0')
const admin=computed(()=>me.value?.role==='ADMIN')
const now=computed(()=>me.value?.now || '')
const days=computed(()=>Array.from({length:7},(_,i)=>{
  const date=new Date(now.value.slice(0,10)+'T12:00:00Z')
  date.setUTCDate(date.getUTCDate()+i)
  return {value:date.toISOString().slice(0,10),label:i===0?'今天':i===1?'明天':'周'+'日一二三四五六'[date.getUTCDay()]}
}))
const room=computed(()=>rooms.value.find(r=>r.id===roomId.value))
const periods=computed(()=>me.value?.slots||[])
const period=k=>periods.value.find(s=>s.key===k)
const range=k=>pad(period(k).start)+':00 – '+pad(period(k).end)+':00'
const ended=k=>now.value>=day.value+'T'+pad(period(k).end)+':00'
const live=computed(()=>now.value>=day.value+'T'+pad(period(slot.value).start)+':00')
const status={BOOKED:'待签到',IN_USE:'使用中',CANCELLED:'已取消',MISSED:'已失约',DONE:'已完成'}
const sum=key=>rooms.value.reduce((a,r)=>a+r[key],0)
function flash(msg,bad=false){
  notice.value=msg; error.value=bad; clearTimeout(toastTimer)
  toastTimer=setTimeout(()=>notice.value='',4000)
}
async function api(path,method='GET',data){
  const headers={}
  if(method!=='GET') headers['X-CSRF-TOKEN']=csrf
  let body=data
  if(data && !(data instanceof URLSearchParams)){headers['Content-Type']='application/json';body=JSON.stringify(data)}
  const res=await fetch('/api/'+path,{method,headers,body})
  const result=await res.json()
  if(!res.ok){
    if(res.status===401 && path!=='login') me.value=null
    throw Error(result.message || '请求未完成，请重试')
  }
  return result
}
async function identity(){
  csrf=(await api('token')).token
  me.value=await api('me')
  day.value=now.value.slice(0,10)
  const available=periods.value.find(p=>!ended(p.key))
  if(!available) day.value=days.value[1].value
  slot.value=available?.key||'AM'
  page.value=admin.value?'admin':'rooms'
  await load()
}
async function load(){
  const id=++sequence
  const who=await api('me')
  if(id!==sequence)return
  me.value=who
  if(!admin.value && day.value<now.value.slice(0,10))day.value=now.value.slice(0,10)
  const query='?day='+day.value+'&slot='+slot.value
  const list=page.value==='mine'?null:await api((admin.value?'admin/':'')+'rooms'+query)
  const rows=page.value==='rooms'?[]:await api(admin.value?'admin/bookings?day='+day.value:'bookings')
  if(id!==sequence)return
  if(list){
    rooms.value=list
    if(!room.value)roomId.value=list[0]?.id
    if(room.value?.taken.includes(seat.value))seat.value=null
  }
  records.value=rows
}
async function run(fn){
  if(busy.value)return
  busy.value=true
  try{await fn()}catch(e){
    flash(e.message,true)
    if(me.value) await load().catch(()=>{})
  }finally{busy.value=false}
}
function login(){run(async()=>{
  const values={username:username.value,password:password.value}
  csrf=(await api('token')).token
  if(registering.value)await api('register','POST',values)
  await api('login','POST',new URLSearchParams(values))
  password.value=''; registering.value=false
  await identity()
})}
function logout(){run(async()=>{
  await api('logout','POST')
  ++sequence;me.value=null;rooms.value=[];records.value=[];seat.value=null;username.value='';notice.value='';adding.value=false
})}
function select(d,k,p=page.value){run(async()=>{
  day.value=d;slot.value=k;page.value=p;seat.value=null
  await load()
})}
function reserve(){run(async()=>{
  const b=await api('bookings','POST',{roomId:roomId.value,day:day.value,slot:slot.value,seat:seat.value})
  seat.value=null;page.value='mine'
  await load(); flash(b.status==='BOOKED'?'预约成功，请按时签到':'已预约并签到')
})}
function act(b,action){
  if(action!=='check-in'&&!confirm(action==='leave'?'确认离座并释放座位？':'确认取消本次预约？'))return
  run(async()=>{await api('bookings/'+b.id+'/'+action,'POST');await load();flash('操作成功')})
}
function manage(r){run(async()=>{
  const data=r?await api('admin/rooms/'+r.id,'PATCH',{enabled:!r.enabled}):await api('admin/rooms','POST',form.value)
  adding.value=false;form.value={name:'',location:'',capacity:24}
  await load();flash(data.message)
})}
onMounted(async()=>{
  try{await identity()}catch(e){if(e.message!=='请先登录')flash(e.message,true)}
  timer=setInterval(()=>{if(me.value&&!busy.value&&!document.hidden)load().catch(e=>flash(e.message,true))},30000)
})
onUnmounted(()=>{clearInterval(timer);clearTimeout(toastTimer)})
</script>
<template>
<div v-if="notice" role="status" class="toast" :class="{bad:error}">{{notice}}</div>
<header><div class="bar">
  <strong class="brand"><i><BookOpen/></i>拾光自习</strong>
  <nav v-if="me&&!admin"><button v-for="(label,key) in {rooms:'预约座位',mine:'我的预约'}" :class="{on:page===key}" @click="select(day,slot,key)">{{label}}</button></nav>
  <span v-if="me" class="user">{{admin?'管理员':me.username}} <button aria-label="退出登录" @click="logout"><LogOut :size="18"/></button></span>
  <small v-else>校园自习室预约系统</small>
</div></header>
<main v-if="!me" class="login">
  <div class="intro"><div class="eyebrow">STUDY SPACE &nbsp; / &nbsp; 校园自习室</div>
  <h1>留一席安静，<br>给专注的自己。</h1>
  <p>查看未来七天的空位，安排下一段自习时光。</p>
  <div class="books"><span v-for="n in 8"></span><SunMedium :size="90" stroke-width="1"/></div></div>
  <form class="card sign" @submit.prevent="login">
    <h2>{{registering?'注册学生账号':'账号登录'}}</h2>
    <label>账号<input v-model.trim="username" placeholder="3–24 位字母、数字或下划线" required pattern="[a-zA-Z0-9_]{3,24}" autocomplete="username"></label>
    <label>密码<input type="password" v-model="password" required placeholder="8–64 位英文、数字或符号" pattern="[!-~]{8,64}" :autocomplete="registering?'new-password':'current-password'"></label>
    <button class="primary wide" :disabled="busy">{{registering?'注册并登录':'登录'}} <ArrowRight :size="18"/></button>
    <button type="button" class="wide link" @click="registering=!registering">{{registering?'返回登录':'还没有账号？注册学生账号'}}</button>
  </form>
</main>
<main v-else-if="slot">
  <div class="title"><div><div class="eyebrow">{{admin?'MANAGEMENT':page==='rooms'?'RESERVATION':'MY BOOKINGS'}}</div>
    <h1>{{admin?'自习室管理':page==='rooms'?'预约座位':'我的预约'}}</h1></div>
    <button class="outline" @click="run(load)"><RefreshCw :size="15"/>刷新</button>
  </div>
  <template v-if="page==='rooms'">
    <div class="filters card">
      <div class="days"><button v-for="d in days" :class="{chosen:day===d.value}" @click="select(d.value,slot)">{{d.label}} <b>{{d.value.slice(5).replace('-','/')}}</b></button></div>
      <div class="slots"><button v-for="s in periods" :disabled="ended(s.key)" :class="{chosen:slot===s.key}" @click="select(day,s.key)"><Clock3 :size="16"/>{{s.label}} {{range(s.key)}}</button></div>
    </div>
    <div class="layout">
      <aside><h3>选择自习室 <small>{{rooms.length}} 间</small></h3>
        <button class="place card" v-for="r in rooms" :class="{current:r.id===roomId}" @click="roomId=r.id;seat=null">
          <b>{{r.name}}<Check v-if="r.id===roomId" :size="18"/></b><small><MapPin :size="14"/>{{r.location}}</small>
          <div class="meter"><div :style="{width:(1-r.taken.length/r.capacity)*100+'%'}"></div></div>
          <small>可选 {{r.capacity-r.taken.length}} / {{r.capacity}} 座</small>
        </button>
      </aside>
      <section v-if="room" class="card map">
        <div class="row"><h3>{{room.name}}</h3><div class="legend"><span>可选</span><span>已占用</span><span>已选</span></div></div>
        <div class="stage">前 方</div>
        <div class="grid">
          <button v-for="n in room.capacity" :aria-label="pad(n)+'号座'" :aria-pressed="seat===n" :disabled="busy||ended(slot)||room.taken.includes(n)" :class="{chosen:seat===n}" @click="seat=seat===n?null:n">{{pad(n)}}</button>
        </div>
        <div v-if="ended(slot)" class="note">该时段已结束，请选择其他时段。</div>
        <div class="row footer"><div><b><Armchair :size="18"/> {{seat?pad(seat)+' 号座':'请在上方选座'}}</b>
          <small>{{day}}　{{range(slot)}}</small></div>
          <button class="primary" :disabled="!seat||busy||ended(slot)" @click="reserve">{{live?'现场预约并签到':'确认预约'}} <ArrowRight :size="16"/></button>
        </div>
      </section>
      <div v-else>暂无开放的自习室</div>
    </div>
    <p class="note"><Info :size="16"/> 每人同一时段限一座。开场前 15 分钟起可签到，开场满 15 分钟未签到将释放座位。已开场的空座可现场预约并直接签到。</p>
  </template>
  <template v-if="admin">
    <div class="row tools"><input aria-label="查询日期" type="date" v-model="day" @change="day&&run(load)"><button class="primary" @click="adding=!adding"><Plus :size="16"/>新增自习室</button></div>
    <form v-if="adding" class="card tools" @submit.prevent="manage()"><input required placeholder="自习室名称" maxlength="30" v-model="form.name"><input required placeholder="地点" maxlength="50" v-model="form.location"><label>座位数 <input type="number" min="6" max="120" required v-model="form.capacity"></label><button class="primary">保存</button></form>
    <div class="stats"><div class="card" v-for="(v,k) in {'开放座位':rooms.reduce((a,r)=>a+(r.enabled?r.capacity:0),0),'当日预约（不含取消）':sum('dailyCount'),'已签到':sum('arrivals'),'失约':sum('missed')}">{{k}}<strong>{{v}}</strong></div></div>
    <h3>开放管理</h3>
    <div class="rooms"><div v-for="r in rooms" class="card"><b>{{r.name}}</b><small>{{r.location}} · {{r.capacity}} 座</small>
      <div class="row"><span>{{r.enabled?'开放中':'已停用'}}　预约 {{r.dailyCount}} 笔</span><button class="outline" @click="manage(r)">{{r.enabled?'停用':'启用'}}</button></div>
    </div></div>
    <h3>当日预约明细</h3>
  </template>
  <template v-if="page!=='rooms'">
    <p v-if="!admin" class="note">开场前 15 分钟至开场后 15 分钟内可签到。提前离开时，请点击“结束自习”释放座位。</p>
    <div v-if="!records.length" class="card empty">暂无预约记录</div>
    <div v-for="b in records" :key="b.id" class="card ticket">
      <div><b>{{b.room}}　{{pad(b.seat)}} 号座</b><small>{{b.location}} <span v-if="admin"> / {{b.username}}</span></small></div>
      <div><b>{{b.day}}</b><small>{{range(b.slot)}}</small></div>
      <span class="badge" :class="b.status">{{status[b.status]}}</span>
      <div v-if="!admin" class="actions">
        <button v-if="b.status==='BOOKED'" class="outline" @click="act(b,'cancel')">取消预约</button>
        <button v-if="b.status==='BOOKED'" class="primary" :disabled="!b.canCheckIn||busy" @click="act(b,'check-in')">签到</button>
        <button v-if="b.status==='IN_USE'" class="primary" @click="act(b,'leave')">结束自习</button>
      </div>
    </div>
  </template>
</main>
</template>
