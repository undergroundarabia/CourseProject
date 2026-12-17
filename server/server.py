"""HolodOS development server. Loopback only. Python 3.9+, no packages."""
import hashlib, hmac, json, os, re, secrets, sqlite3, time, uuid
from contextlib import closing
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

DB = Path(os.environ.get("HOLODOS_DB", Path.home()/".holodos"/"server.db"))
PORT = 8765

def connect():
    DB.parent.mkdir(mode=0o700,parents=True,exist_ok=True)
    db=sqlite3.connect(DB,timeout=10)
    db.row_factory=sqlite3.Row
    db.execute("PRAGMA foreign_keys=ON")
    return db

def init():
    with closing(connect()) as db:
        db.executescript(Path(__file__).with_name("schema.sql").read_text(encoding="utf-8"))

def digest(s):
    return hashlib.sha256(s.encode()).hexdigest()

def password_hash(password,salt):
    return hashlib.pbkdf2_hmac("sha256",password.encode(),salt,600000)

def check(value,msg="Некорректные данные"):
    if not value:
        raise ValueError(msg)

def validate(data):
    check(isinstance(data,dict))
    for k,n in (("pantry",6),("shopping",3),("history",4)):
        rows=data[k]
        check(isinstance(rows,list) and len(rows)<=5000)
        for row in rows:
            check(isinstance(row,list) and len(row)==n)
            if k=="history":
                check(all(type(x)==str for x in row[:3]) and type(row[3])==int)
                continue
            j=int(k=="pantry")
            check(type(row[j])==int and 0<row[j]<2**63)
            check(type(row[j+1]) in (float,int) and 0<row[j+1]<1e15)
            if j:
                check(type(row[0])==str and type(row[3])==int and abs(row[3])<10000000 and type(row[4])==str and type(row[5])==int)
            else:
                check(type(row[2])==int and row[2] in (0,1))
        if k!="history":
            check(len(set(x[0] for x in rows))==len(rows))

def request(op,p,token=""):
    now=int(time.time())
    new=lambda: str(uuid.uuid4())
    if op in ("signup","login"):
        email=p["email"].strip().lower()
        check(re.fullmatch(r"[^@\s]+@[^@\s]+\.[^@\s]+",email) and len(email)<255,"Проверьте почту")
        check(8<=len(p["password"])<=256,"Пароль от 8 до 256 символов")
        with closing(connect()) as db:
            user=db.execute("select * from users where email=?",(email,)).fetchone()
        salt=user["salt"] if user else secrets.token_bytes(16)
        pw=password_hash(p["password"],salt)
        with closing(connect()) as db,db:
            if op=="signup":
                check(not user,"Почта уже занята")
                name=p["name"].strip()
                check(0<len(name)<=50,"Введите имя")
                uid=new()
                db.execute("insert into users values (?,?,?,?,?,null,null)",(uid,email,name,salt,pw))
            else:
                check(user and hmac.compare_digest(user["pw"],pw),"Проверьте почту и пароль")
                uid=user["id"]
            key=secrets.token_urlsafe(32)
            db.execute("delete from sessions where expires<=?",(now,))
            db.execute("insert into sessions values (?,?,?)",(digest(key),uid,now+86400))
            return {"token":key}
    with closing(connect()) as db,db:
        db.execute("begin immediate")
        user=db.execute("select u.* from users u join sessions s on s.uid=u.id where s.hash=? and s.expires>?",(digest(token),now)).fetchone()
        check(user,"Необходимо войти заново")
        uid,fid=user["id"],user["family"]
        if op=="logout":
            db.execute("delete from sessions where hash=?",(digest(token),))
            return {}
        if op in ("create","join"):
            check(not fid,"Вы уже в семье")
            if op=="create":
                fid=new()
                name=p["name"].strip()
                check(0<len(name)<=64,"Введите название семьи")
                db.execute("insert into families(id,name) values (?,?)",(fid,name))
            else:
                inv=db.execute("select family from invites where hash=? and expires>?",(digest(p["code"].strip()),now)).fetchone()
                check(inv,"Код неверен или истёк")
                fid=inv[0]
                db.execute("delete from invites where family=?",(fid,))
            db.execute("update users set family=?,role=? where id=?",(fid,"OWNER" if op=="create" else "ADULT",uid))
        elif op in ("invite","revoke","role"):
            check(fid and user["role"]=="OWNER","Только владелец семьи")
            if op=="role":
                check(p["role"] in ("CHILD","ADULT"))
                check(db.execute("update users set role=? where family=? and id=? and role!='OWNER'",(p["role"],fid,p["id"])).rowcount)
                return {}
            db.execute("delete from invites where family=?",(fid,))
            if op=="invite":
                code=secrets.token_urlsafe(32)
                db.execute("insert into invites values (?,?,?)",(fid,digest(code),now+86400))
                return {"code":code}
            return {}
        elif op=="save":
            check(fid and user["role"] in ("ADULT","OWNER","CHILD"))
            validate(p["data"])
            ok=db.execute("update families set data=?,rev=rev+1 where id=? and rev=?",(json.dumps(p["data"],ensure_ascii=False,allow_nan=False),fid,p["rev"])).rowcount
            if not ok:
                return {"conflict":True}
        else:
            check(op=="load")
        if not fid:
            return {"uid":uid}
        family=db.execute("select * from families where id=?",(fid,)).fetchone()
        members=[dict(r) for r in db.execute("select id,name,role from users where family=? order by rowid",(fid,))]
        return dict(uid=uid,family=fid,name=family["name"],rev=family["rev"],members=members,data=json.loads(family["data"]))

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/health":
            self.send_error(404)
            return
        self.send_response(200)
        self.end_headers()
        self.wfile.write(b"holodos-v1")
    def do_POST(self):
        try:
            check(self.headers.get_content_type()=="application/json" and not self.headers.get("Origin"))
            size=int(self.headers["Content-Length"])
            check(0<size<=2000000)
            result=request(self.path.strip("/"),json.loads(self.rfile.read(size)),self.headers.get("Authorization","").removeprefix("Bearer "))
            status=200
        except ValueError as exc:
            status,result=400,{"error":str(exc)[:120]}
        except (sqlite3.Error,TypeError,KeyError,AttributeError,OverflowError):
            status,result=400,{"error":"Проверьте данные запроса"}
        data=json.dumps(result,ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type","application/json; charset=utf-8")
        self.send_header("Content-Length",str(len(data)))
        self.send_header("Cache-Control","no-store")
        self.end_headers()
        self.wfile.write(data)

if __name__=="__main__":
    init()
    print("HolodOS http://127.0.0.1:8765 • Ctrl+C to stop",flush=True)
    ThreadingHTTPServer(("127.0.0.1",PORT),Handler).serve_forever()
