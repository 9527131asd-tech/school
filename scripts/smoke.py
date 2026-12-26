"""Exercise real HTTP endpoints against a running API and MySQL."""
from concurrent.futures import ThreadPoolExecutor
import json, os, secrets, time
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError

BASE = os.environ.get("API_URL", "http://127.0.0.1:8080/api")
def call(path, method="GET", body=None, token=None, expect=200):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = Request(BASE + path, data=None if body is None else json.dumps(body).encode(),
                  method=method, headers=headers)
    try:
        response = urlopen(req, timeout=8)
    except HTTPError as error:
        response = error
    with response:
        raw = response.read()
        assert response.status == expect, (method, path, response.status, raw)
        return json.loads(raw) if raw else None

for attempt in range(90):
    try:
        call("/me", expect=401)
        break
    except (URLError, ConnectionError):
        time.sleep(2)
else:
    raise RuntimeError("API did not become ready")

suffix = secrets.token_hex(4)
def account(prefix, organizer=False):
    form = dict(username=prefix+suffix, password=secrets.token_hex(10))
    if organizer:
        form["invite"]=os.environ["ORGANIZER_INVITE"]
    return call("/register","POST",form)["token"]

owner, student, second = account("owner",True), account("stu"), account("other")
now = int(time.time())
form = dict(title="校园志愿招募", details="测试活动", venue="模拟场地", tags="志愿,服务",
            starts=now+600, closes=now+300, opens=now-120, ends=now+900,
            lat=30.5, lng=114.3, radius=100, capacity=1)
call("/events","POST",form,student,403)
def create(**changes):
    return call("/events","POST",form | changes,owner)["id"]
event = create()
earlier = create(tags="音乐", starts=now+500)
later = create(starts=now+700)
ids = {event,earlier,later}
def order():
    return [r["id"] for r in call("/events",token=student) if r["id"] in ids]
assert order()==[earlier,event,later]
call("/me/interests","PUT",{"tags":"服务，志愿"},student)
assert order()==[event,later,earlier]
path=f"/events/{event}"
point={"lat":30.5,"lng":114.3}
call(path+"/checkin","POST",point,student,409)
call(path+"/register","POST",token=student)
call(path+"/register","POST",token=student)
call(path+"/register","POST",token=second,expect=409)
call(path+"/checkin","POST",{"lat":0,"lng":0},student,409)
call(path+"/checkin","POST",{"lat":91,"lng":0},student,400)
first=call(path+"/checkin","POST",point,student)
assert first["distance_m"]==0
assert call(path+"/checkin","POST",point,student)["checked"]==first["checked"]
assert len(call(path+"/roster",token=owner))==1
call(path+"/roster",token=student,expect=403)
call(path+"/register","DELETE",token=student,expect=409)
assert any(r["id"]==event for r in call("/events?mode=mine",token=student))
future=create(opens=now+100)
call(f"/events/{future}/register","POST",token=student)
call(f"/events/{future}/checkin","POST",point,student,409)
call(f"/events/{future}/register","DELETE",token=student)
def compete(t):
    try:
        call(f"/events/{later}/register","POST",token=t)
        return 200
    except AssertionError as e:
        return e.args[0][2]
with ThreadPoolExecutor(2) as pool:
    assert sorted(pool.map(compete,[student,second]))==[200,409]
call(path+"/withdraw","POST",token=owner)
assert not call(path,token=student)["event"]["listed"]
call("/logout","POST",token=student)
call("/me",token=student,expect=401)
print("HTTP/MySQL smoke suite passed")
