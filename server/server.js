require("dotenv").config();
const express = require("express");
const helmet = require("helmet");
const rateLimit = require("express-rate-limit");
const Database = require("better-sqlite3");
const bcrypt = require("bcryptjs");
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");

const app = express();
const port = Number(process.env.PORT || 3000);
const adminEmail = String(process.env.ADMIN_EMAIL || "").trim().toLowerCase();
const adminPassword = String(process.env.ADMIN_PASSWORD || "");
const sessionSecret = String(process.env.SESSION_SECRET || "");
const dbFile = process.env.DATABASE_FILE || "./data/users.db";
if (!adminEmail || adminPassword.length < 14 || sessionSecret.length < 32) {
  console.error("Configure ADMIN_EMAIL, ADMIN_PASSWORD (14+ chars), SESSION_SECRET (32+ chars).");
  process.exit(1);
}
fs.mkdirSync(path.dirname(path.resolve(dbFile)), { recursive: true });
const db = new Database(dbFile);
db.pragma("journal_mode = WAL");
db.exec(`
CREATE TABLE IF NOT EXISTS users (
 id INTEGER PRIMARY KEY AUTOINCREMENT, email TEXT NOT NULL UNIQUE,
 password_hash TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1,
 created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS sessions (
 token_hash TEXT PRIMARY KEY, user_id INTEGER NOT NULL,
 expires_at INTEGER NOT NULL, created_at INTEGER NOT NULL,
 FOREIGN KEY(user_id) REFERENCES users(id)
);`);
app.disable("x-powered-by");
app.use(helmet());
app.use(express.json({ limit: "8kb" }));
app.use("/api/", rateLimit({ windowMs: 15*60*1000, limit: 30, standardHeaders: true, legacyHeaders: false }));
app.use("/admin/", rateLimit({ windowMs: 15*60*1000, limit: 40, standardHeaders: true, legacyHeaders: false }));
app.use(express.static(path.join(__dirname, "public")));
const now = () => Math.floor(Date.now()/1000);
const sha = s => crypto.createHash("sha256").update(s).digest("hex");
const validEmail = s => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(s);
const safeEqual = (a,b) => { const x=Buffer.from(String(a)), y=Buffer.from(String(b)); return x.length===y.length && crypto.timingSafeEqual(x,y); };
function adminOnly(req,res,next) {
 const em=(req.get("x-admin-email")||"").toLowerCase(), pw=req.get("x-admin-password")||"";
 if(!safeEqual(em,adminEmail)||!safeEqual(pw,adminPassword)) return res.status(401).json({error:"Admin authentication required"});
 next();
}
function userAuth(req,res,next) {
 const token=(req.get("authorization")||"").replace(/^Bearer\s+/i,"");
 if(!token) return res.status(401).json({error:"Login required"});
 const row=db.prepare(`SELECT users.id,users.email,users.active,sessions.expires_at FROM sessions JOIN users ON users.id=sessions.user_id WHERE sessions.token_hash=?`).get(sha(token));
 if(!row||!row.active||row.expires_at<=now()) return res.status(401).json({error:"Session expired"});
 req.user=row; next();
}
app.post("/admin/users",adminOnly,async(req,res)=>{
 const email=String(req.body?.email||"").trim().toLowerCase(), password=String(req.body?.password||"");
 if(!validEmail(email)) return res.status(400).json({error:"Enter a valid email"});
 if(password.length<10||password.length>128) return res.status(400).json({error:"Password must be 10–128 characters"});
 try {
  const hash=await bcrypt.hash(password,12), t=now();
  const result=db.prepare("INSERT INTO users(email,password_hash,created_at,updated_at) VALUES(?,?,?,?)").run(email,hash,t,t);
  res.status(201).json({id:result.lastInsertRowid,email,active:true});
 } catch(e) {
  if(String(e.code).includes("SQLITE_CONSTRAINT")) return res.status(409).json({error:"Email already exists"});
  res.status(500).json({error:"Could not create account"});
 }
});
app.get("/admin/users",adminOnly,(_req,res)=>{
 res.json({users:db.prepare("SELECT id,email,active,created_at,updated_at FROM users ORDER BY id DESC LIMIT 500").all()});
});
app.put("/admin/users/:id/password",adminOnly,async(req,res)=>{
 const id=Number(req.params.id), password=String(req.body?.password||"");
 if(!Number.isInteger(id)||id<1) return res.status(400).json({error:"Invalid user id"});
 if(password.length<10||password.length>128) return res.status(400).json({error:"Password must be 10–128 characters"});
 const hash=await bcrypt.hash(password,12);
 const result=db.prepare("UPDATE users SET password_hash=?,updated_at=? WHERE id=?").run(hash,now(),id);
 if(!result.changes) return res.status(404).json({error:"User not found"});
 db.prepare("DELETE FROM sessions WHERE user_id=?").run(id);
 res.json({success:true,sessions_revoked:true});
});
app.put("/admin/users/:id/status",adminOnly,(req,res)=>{
 const id=Number(req.params.id), active=req.body?.active;
 if(!Number.isInteger(id)||id<1||typeof active!=="boolean") return res.status(400).json({error:"Invalid id or active value"});
 const result=db.prepare("UPDATE users SET active=?,updated_at=? WHERE id=?").run(active?1:0,now(),id);
 if(!result.changes) return res.status(404).json({error:"User not found"});
 if(!active) db.prepare("DELETE FROM sessions WHERE user_id=?").run(id);
 res.json({success:true,active});
});
app.post("/api/auth/login",async(req,res)=>{
 const email=String(req.body?.email||"").trim().toLowerCase(), password=String(req.body?.password||"");
 if(!validEmail(email)||!password) return res.status(400).json({authenticated:false});
 const user=db.prepare("SELECT id,email,password_hash,active FROM users WHERE email=?").get(email);
 const ok=user&&user.active&&await bcrypt.compare(password,user.password_hash);
 if(!ok) return res.status(200).json({authenticated:false,error:"Invalid credentials"});
 const token=crypto.randomBytes(32).toString("base64url"), t=now(), expiry=t+7*24*60*60;
 db.prepare("INSERT INTO sessions(token_hash,user_id,expires_at,created_at) VALUES(?,?,?,?)").run(sha(token),user.id,expiry,t);
 res.json({authenticated:true,token,expires_at:expiry,user:{id:user.id,email:user.email}});
});
app.get("/api/me",userAuth,(req,res)=>res.json({authenticated:true,user:{id:req.user.id,email:req.user.email}}));
app.post("/api/auth/logout",userAuth,(req,res)=>{
 const token=(req.get("authorization")||"").replace(/^Bearer\s+/i,"");
 db.prepare("DELETE FROM sessions WHERE token_hash=?").run(sha(token)); res.json({success:true});
});
app.get("/health",(_req,res)=>res.json({ok:true}));
app.listen(port,()=>console.log(`DRIP ALIEN auth server listening on ${port}`));
