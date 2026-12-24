"""在专用测试库运行。创建 12 个随机账号，使用第二天上午的空座，保留测试历史。"""
import datetime, json, secrets, urllib.request, urllib.error, urllib.parse, http.cookiejar
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier
from time import perf_counter
from collections import Counter

class Session:
    def __init__(self):
        self.http=urllib.request.build_opener(urllib.request.ProxyHandler({}),
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.token=self.call("token")["token"]

    def call(self,path,data=None,expect=200):
        headers={"X-CSRF-TOKEN":self.token} if data is not None else {}
        if data is not None:
            if path=="login":
                data=urllib.parse.urlencode(data).encode()
            else:
                headers["Content-Type"]="application/json"
                data=json.dumps(data).encode()
        req=urllib.request.Request("http://127.0.0.1:18268/api/"+path,data,headers)
        try:
            res=self.http.open(req,timeout=20)
        except urllib.error.HTTPError as exc:
            res=exc
        with res:
            obj=json.load(res)
            if expect is None: return res.code,obj
            assert res.code==expect,(path,res.code,obj)
            return obj

    def login(self,name,pw,signup=False):
        values=dict(username=name,password=pw)
        if signup:self.call("register",values)
        self.call("login",values)
        self.token=self.call("token")["token"]
        return self

def run():
    guests=[Session() for i in range(12)]
    guests[0].call("bookings",expect=401)
    for g in guests:g.login("t"+secrets.token_hex(6),secrets.token_hex(9),True)
    first=guests[0]
    today=datetime.date.fromisoformat(first.call("me")["now"][:10])
    day=str(today+datetime.timedelta(days=1))
    query="rooms?day="+day+"&slot=AM"
    first.call("admin/"+query,expect=403)
    rooms=first.call(query)
    r=rooms[0]
    seat=next(n for n in range(1,r["capacity"]+1) if n not in r["taken"])
    req=dict(roomId=r["id"],seat=seat,day=day,slot="AM")
    first.call("bookings",dict(req,seat=r["capacity"]+1),400)
    first.call("bookings",dict(req,day=str(today+datetime.timedelta(days=7))),400)
    barrier=Barrier(len(guests))
    def race(g):
        barrier.wait()
        return g.call("bookings",req,None)
    with ThreadPoolExecutor(len(guests)) as pool:
        results=list(pool.map(race,guests))
    codes=Counter(code for code,b in results)
    print("concurrent",codes)
    assert codes=={200:1,409:11}
    idx=next(i for i,r in enumerate(results) if r[0]==200)
    a,b=guests[idx],guests[(idx+1)%len(guests)]
    path="bookings/"+str(results[idx][1]["id"])
    a.call("bookings",dict(req,roomId=rooms[1]["id"]),409)
    b.call(path+"/cancel",{},403)
    a.call(path+"/check-in",{},409)
    a.call(path+"/cancel",{})
    a.call(path+"/cancel",{},409)
    new=b.call("bookings",req)
    b.call("bookings/"+str(new["id"])+"/cancel",{})
    assert seat not in first.call(query)[0]["taken"]
    print("PASS auth, role, bounds, same user, owner, early check-in, repeat cancel, rebook")
    samples=[]
    for i in range(105):
        t=perf_counter()
        first.call(query)
        if i>=5:samples.append((perf_counter()-t)*1000)
    print("100 sequential GET /api/rooms: median %.2f ms, p95 %.2f ms, max %.2f ms" %
          ((sorted(samples)[49]+sorted(samples)[50])/2,sorted(samples)[94],max(samples)))

if __name__=="__main__":run()
