/* 6 Dec 2026 (pending-list MT: W1-W5, T1-T5, A1-A9, locked with mockups)
 *  · 📢 Announcements: a button next to the 🔔 bell for people with Announcements access. Write, photo, Show till, Send to,
 *    Notify now; the live ones show "8 of 10 seen" (the phone notes it quietly, no button); History below with Post again.
 *  · Follow-up task for many people: one window, opened from Meetings, Team Performance › Person and Team › People.
 *    Each picked person gets his own task; the giver's phone makes one follow-up per person (webFu).
 *  · Home top card settings (config/home, whole office) and the weekly top 3 (config/top3), saved by the website of the
 *    owner (or anyone whose Team Performance reaches everyone) once the week has closed.
 */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, esc = RB.esc, first = RB.first, DAY = 86400000;
  const $m = () => document.getElementById("modal");
  const close = () => ($m().innerHTML = "");
  const me = () => RB.member(RB.uidOf()) || D.me || { name: "Owner", managers: [] };
  const active = () => D.members.filter((m) => m.status === "active");
  const sod = (t) => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
  const addDays = (t, n) => { const d = new Date(t); d.setDate(d.getDate() + n); return d.getTime(); };
  const dayL = (t) => new Date(t).toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short" });
  const clk = (t) => new Date(t).toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" });
  const UR = /[؀-ۿ]/;
  const urIn = (el) => { if (el) { const f = () => el.classList.toggle("urt", UR.test(el.value)); el.addEventListener("input", f); f(); } };

  // ------------------------------------------------------------------ Home top card settings (config/home)
  const HOME_DEF = { an: true, tp: true, nt: true, order: ["an", "tp", "nt"], secs: 3, day: 0, min: 840 };
  const CARD = { an: "Announcements", tp: "Top performers", nt: "Notices" };
  const home = () => {
    const h = Object.assign({}, HOME_DEF, D.home || {});
    const o = (Array.isArray(h.order) ? h.order : []).filter((k) => CARD[k]);
    h.order = o.concat(HOME_DEF.order.filter((k) => !o.includes(k))).slice(0, 3);
    h.secs = Math.min(60, Math.max(2, Math.round(Number(h.secs) || 3)));
    return h;
  };
  async function saveHome(patch) {
    const h = Object.assign(home(), patch, { updatedAt: Date.now() });
    D.home = h;
    if (!RB.DEMO) await RB.Store.saveConfig("home", h);
    RB.stSaved ? RB.stSaved() : RB.toast("Saved");
    setTimeout(RB.render, 0);   // not inside the change event: the redraw would blur the box and fire it again
  }
  const DAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
  const hm = (m) => { const h = Math.floor(m / 60), x = m % 60; return ((h + 11) % 12 + 1) + ":" + String(x).padStart(2, "0") + " " + (h < 12 ? "AM" : "PM"); };
  /** Settings › Phone app settings › Home top card: one value for the whole office (like Late reasons). */
  function homeHtml() {
    const h = home(), ed = RB.isOwner();
    const dis = ed ? "" : "pointer-events:none;opacity:.6";
    const sw = (k, t, d) => `<div class="st-sw"><span class="w"><b>${esc(t)}${RB.stInfo(d)}</b></span><button class="sw ${h[k] ? "on" : ""}" role="switch" aria-checked="${!!h[k]}" aria-label="${esc(t)}" data-hcsw="${k}" style="${dis}"></button></div>`;
    const sel = (i) => `<select data-hcord="${i}" aria-label="${["1st", "2nd", "3rd"][i]} card" style="max-width:220px;${dis}">${Object.keys(CARD).map((k) => `<option value="${k}" ${h.order[i] === k ? "selected" : ""}>${CARD[k]}</option>`).join("")}</select>`;
    const times = []; for (let m = 6 * 60; m <= 22 * 60; m += 30) times.push(m);
    return `<div class="hint" style="margin-bottom:12px"><b>Whole office:</b> the same for every person and designation (like Late reasons). Phones show these 🔒 and can't change them.</div>
      <div class="phcards">
      <div class="card st-card phcard"><h4 class="st-h">Which cards show</h4>
        ${sw("an", "Announcements", "On: announcements posted from the 📢 button show in the Home top card of the people they were sent to.")}
        ${sw("tp", "Top performers (weekly top 3)", "On: last week's top 3 (Sunday to Saturday, by Team Performance score) show on Home for the whole week, from the day and time below.")}
        ${sw("nt", "Notices", "On: app notices (Update ready, new features, finish setup) show in the card.")}</div>
      <div class="card st-card phcard"><h4 class="st-h">Card order</h4>
        ${[0, 1, 2].map((i) => RB.stField(["1st card", "2nd card", "3rd card"][i], i ? "" : "The card Home shows first. If two places pick the same card, the next free one is used.", sel(i))).join("")}</div>
      <div class="card st-card phcard"><h4 class="st-h">Swiping</h4>
        ${RB.stField("Swipe to the next card every", "Type any number from 2 to 60. The card moves to the next one by itself after this many seconds, with a smooth slide. It stops while a finger is on it.", `<span style="display:inline-flex;align-items:center;gap:8px;${dis}"><input type="number" min="2" max="60" step="1" value="${h.secs}" data-hcsecs aria-label="Seconds" style="width:84px;text-align:center"><span class="sub">seconds</span></span>`)}</div>
      <div class="card st-card phcard"><h4 class="st-h">New top 3</h4>
        ${RB.stField("New top 3 shows from", "The day the phones show the new winners, after the weekly meeting. The winners are the scores of the 7 full days before this day (Sunday to Saturday when it is Sunday).", `<div class="seg" style="${dis}">${DAYS.map((d, i) => `<button data-hcday="${i}" class="${h.day === i ? "on" : ""}">${d}</button>`).join("")}</div>`)}
        ${RB.stField("At", "Example: Sunday 2 PM. The meeting ends around 1 to 1:30 PM.", `<select data-hcmin aria-label="Time" style="max-width:160px;${dis}">${times.map((m) => `<option value="${m}" ${h.min === m ? "selected" : ""}>${hm(m)}</option>`).join("")}</select>`)}
        ${topNow()}</div>
      </div>`;
  }
  function topNow() {
    const t = D.top3, sh = t && t.list && t.list.length ? t : null;
    if (!sh) return `<div class="sub" style="margin-top:8px">No winners saved yet. They are saved by itself when you (or anyone whose Team Performance shows the whole team) open the website after the week closes.</div>`;
    return `<div class="sub" style="margin-top:8px">Saved: ${sh.list.map((p) => ["🥇", "🥈", "🥉"][p.rank - 1] + " " + esc(first(p.name))).join(" · ")} · ${dayL(sh.from)} – ${dayL(sh.to - 1)} · on phones from ${dayL(sh.showAt)}, ${clk(sh.showAt)}</div>`;
  }
  function homeBind(root) {
    if (!root || !RB.isOwner()) return;
    root.querySelectorAll("[data-hcsw]").forEach((b) => (b.onclick = () => saveHome({ [b.dataset.hcsw]: !home()[b.dataset.hcsw] })));
    root.querySelectorAll("[data-hcord]").forEach((s) => (s.onchange = () => {
      const o = home().order.slice(), i = Number(s.dataset.hcord), v = s.value, j = o.indexOf(v);
      if (j >= 0) o[j] = o[i]; o[i] = v; saveHome({ order: o });
    }));
    const n = root.querySelector("[data-hcsecs]");
    if (n) n.onchange = () => { const v = Math.round(Number(n.value)); if (v === home().secs) return; if (!(v >= 2 && v <= 60)) { RB.toast("Type a number from 2 to 60"); n.value = home().secs; return; } saveHome({ secs: v }); };
    root.querySelectorAll("[data-hcday]").forEach((b) => (b.onclick = () => saveHome({ day: Number(b.dataset.hcday) })));
    const t = root.querySelector("[data-hcmin]"); if (t) t.onchange = () => saveHome({ min: Number(t.value) });
  }

  // ------------------------------------------------------------------ weekly top 3 (config/top3)
  /** The latest show day at or before now, and its week: [show day − 7 days, show day). */
  function topWeek(now) {
    const h = home(); let s = sod(now);
    while (new Date(s).getDay() !== h.day) s = addDays(s, -1);
    return { from: addDays(s, -7), to: s, showAt: s + h.min * 60000 };
  }
  function topList(w) {
    const T = RB.tp; if (!T) return [];
    const hid = new Set(T.cfg().hidden);
    const rows = active().filter((m) => !hid.has(m.uid)).map((m) => {
      const f = T.facts(m.uid, w.from, w.to, w.to), d = T.dosPct(T.dosDays(m.uid, w.from, w.to, w.to));
      return { m, score: T.score(f.on, d.pct) };
    }).filter((r) => r.score != null).sort((a, b) => b.score - a.score || first(a.m.name).localeCompare(first(b.m.name)));
    return rows.slice(0, 3).map((r, i) => ({ uid: r.m.uid, name: r.m.name || "", photo: r.m.photo || "", score: r.score, rank: i + 1 }));
  }
  let topTry = 0;
  /** Saves the winners once per week, from a website that reads the whole team (rules: owner or Team Performance "Whole RB"). */
  function topSave() {
    if (RB.DEMO || !D.team || Date.now() - topTry < 60000) return;
    const all = RB.isOwner() || (RB.level("app") !== "none" && RB.scope() === "all");
    if (!all || !RB.tp || !active().length) return;
    const w = topWeek(Date.now()), cur = D.top3 || {};
    if (cur.from === w.from && cur.showAt === w.showAt) return;
    // Wait until every phone's day has arrived (they come one by one after sign-in).
    if (active().some((m) => D.days[m.uid] === undefined) && Date.now() - (RB._annStart || 0) < 30000) return;
    topTry = Date.now();
    const list = topList(w);
    const prev = cur.list && cur.from !== w.from ? cur.list : cur.prev || [];
    const doc = { from: w.from, to: w.to, showAt: w.showAt, list, prev, at: Date.now(), by: RB.uidOf() };
    D.top3 = doc;
    RB.Store.saveConfig("top3", doc).catch(() => {});
  }

  // ------------------------------------------------------------------ 📢 Announcements
  const can = () => RB.isOwner() || RB.level("announce") === "edit";
  const anns = () => (D.ann || []).slice().sort((a, b) => (b.at || 0) - (a.at || 0));
  const isLive = (a, now) => !a.removedAt && (a.till || 0) > now;
  const recips = (a) => (a.to && a.to.length ? a.to : active().map((m) => m.uid).filter((u) => u !== a.byUid));
  const photoUrl = (a) => (a.photo ? (typeof a.photo === "string" ? a.photo : a.photo.toBase64 ? a.photo.toBase64() : "") : "");
  let F = null, histN = 10;
  const blank = () => ({ id: null, title: "", body: "", photo: "", till: 7, tillAt: 0, to: new Set(active().map((m) => m.uid).filter((u) => u !== RB.uidOf())), notify: false });
  function tillAt(f) { return f.till === "pick" ? f.tillAt : sod(Date.now()) + (f.till + 1) * DAY - 1; }
  function annOpen(prefill) {
    if (!can()) return;
    F = Object.assign(blank(), prefill || {}); histN = 10;
    annDraw();
  }
  function annDraw() {
    const now = Date.now(), list = anns(), live = list.filter((a) => isLive(a, now)), old = list.filter((a) => !isLive(a, now));
    const people = active().filter((m) => m.uid !== RB.uidOf()).sort((a, b) => first(a.name).localeCompare(first(b.name)));
    const all = people.every((p) => F.to.has(p.uid));
    const tillChip = (v, l) => `<button class="pk ${F.till === v ? "on" : ""}" data-till="${v}">${l}</button>`;
    const seenRow = (a) => {
      const r = recips(a), seen = r.filter((u) => a.seen && a.seen[u]), not = r.filter((u) => !(a.seen && a.seen[u]));
      const pct = r.length ? Math.round((seen.length / r.length) * 100) : 0;
      return `<div class="an-seen"><span><b>${seen.length} of ${r.length}</b> seen</span><div class="an-bar"><i style="width:${pct}%"></i></div>${isLive(a, now) ? `<button class="link" data-aned="${a.id}">✎ Edit</button><button class="link" data-anrm="${a.id}">Remove</button>` : `<button class="link" data-anag="${a.id}">↻ Post again</button>`}</div>
        ${isLive(a, now) && not.length ? `<div class="an-not">Not seen yet: ${not.map((u) => esc(first((RB.member(u) || {}).name || "?"))).join(", ")}</div>` : ""}`;
    };
    const row = (a) => {
      const r = recips(a), who = a.to && a.to.length ? r.length + (r.length === 1 ? " person" : " people") : "everyone";
      const end = a.removedAt ? "removed early" + (a.removedBy ? " by " + esc(first(a.removedByName || "")) : "") : "till " + dayL(a.till);
      return `<div class="an-row ${isLive(a, now) ? "" : "old"}"><b>${esc(a.title)}</b><div class="an-m">By ${esc(first(a.byName))} · ${dayL(a.at)}${isLive(a, now) ? " · till " + dayL(a.till) : " to " + (a.removedAt ? dayL(a.removedAt) + " · " + end : dayL(a.till) + " · ended")} · ${who}${a.photo ? " · 📷 photo" : ""}${a.notify ? " · 🔔 notified" : ""}</div>${seenRow(a)}</div>`;
    };
    const tAt = tillAt(F);
    $m().innerHTML = `<div class="back"><div class="dlg wide an-dlg"><div class="an-h"><b style="font-size:19px">📢 Announcements</b><span class="sub">Shows in the top card on their phone's Home</span><button class="link an-x" id="anx" aria-label="Close">✕</button></div>
      <div class="an-cols"><div class="an-c"><div class="lbl">${F.id ? "EDIT ANNOUNCEMENT" : "NEW ANNOUNCEMENT"}</div>
        <input id="ant" maxlength="120" placeholder="Short title (shows on the card)" value="${esc(F.title)}" aria-label="Title">
        <div class="lbl">Details</div><textarea id="anb" rows="4" placeholder="Full text (shows when they tap Read)" aria-label="Details">${esc(F.body)}</textarea>
        <div class="lbl">Photo</div><div class="an-ph">${F.photo ? `<img src="data:image/jpeg;base64,${F.photo}" alt="Photo"><button class="link" id="anpx">✕ Remove photo</button>` : `<label class="pk" style="cursor:pointer">📷 Add photo<input type="file" accept="image/*" id="anpf" hidden></label>`}</div>
        <div class="lbl">Show till</div><div>${tillChip(1, "1 day")}${tillChip(3, "3 days")}${tillChip(7, "7 days")}<label class="pk ${F.till === "pick" ? "on" : ""}" style="cursor:pointer">Pick a date<input type="date" id="anpd" min="${new Date().toISOString().slice(0, 10)}" value="${F.till === "pick" && F.tillAt ? new Date(F.tillAt).toISOString().slice(0, 10) : ""}" style="width:auto;margin-left:6px;padding:2px 6px"></label></div>
        <div class="sub" style="margin-top:4px">${tAt > now ? "Stays on Home till " + dayL(tAt) + ", end of the day" : "Pick a date"}</div>
        <div class="an-sw"><span><b>Notify now</b><small>Their phone rings once. Only for urgent news. During quiet hours it waits until they end.</small></span><button class="sw ${F.notify ? "on" : ""}" role="switch" aria-checked="${F.notify}" aria-label="Notify now" id="ann"></button></div>
      </div>
      <div class="an-c"><div class="lbl">SEND TO</div><div class="an-ppl"><label class="all"><input type="checkbox" id="anall" ${all ? "checked" : ""}> Select all <span class="d">${F.to.size} of ${people.length} picked</span></label>
        ${people.map((p) => `<label><input type="checkbox" data-anto="${p.uid}" ${F.to.has(p.uid) ? "checked" : ""}> ${esc(first(p.name))}<span class="d">${esc(p.designation || (RB.seatOfUid(p.uid) || {}).designation || "")}</span></label>`).join("")}</div></div></div>
      <div class="an-ft">${F.id ? '<button class="link" id="annew">+ New instead</button>' : ""}<span class="sp"></span><button class="link" id="anc">Cancel</button><button class="btnp" id="anpost">${F.id ? "Save" : "📢 Post"}</button></div>
      <div class="lbl" style="margin-top:6px">LIVE NOW · ${live.length}</div>${live.map(row).join("") || '<div class="sub">Nothing live right now.</div>'}
      <div class="lbl" style="margin-top:14px">HISTORY · ENDED OR REMOVED · ${old.length}</div>${old.slice(0, histN).map(row).join("") || '<div class="sub">No past announcements yet.</div>'}
      ${old.length > histN ? `<button class="link" id="anmore" style="margin-top:8px">Show older (${old.length - histN})</button>` : ""}
    </div></div>`;
    const g = (id) => document.getElementById(id);
    const keep = () => { F.title = g("ant").value; F.body = g("anb").value; };
    urIn(g("ant")); urIn(g("anb"));
    g("anx").onclick = g("anc").onclick = close;
    g("ant").oninput = () => (F.title = g("ant").value);
    g("anb").oninput = () => (F.body = g("anb").value);
    $m().querySelectorAll("[data-till]").forEach((b) => (b.onclick = () => { keep(); F.till = Number(b.dataset.till); annDraw(); }));
    g("anpd").onchange = () => { keep(); const v = g("anpd").value; if (v) { const [y, mo, d] = v.split("-").map(Number); F.till = "pick"; F.tillAt = new Date(y, mo - 1, d, 23, 59, 59).getTime(); } annDraw(); };
    g("ann").onclick = () => { keep(); F.notify = !F.notify; annDraw(); };
    g("anall").onchange = () => { keep(); F.to = g("anall").checked ? new Set(people.map((p) => p.uid)) : new Set(); annDraw(); };
    $m().querySelectorAll("[data-anto]").forEach((c) => (c.onchange = () => { keep(); if (c.checked) F.to.add(c.dataset.anto); else F.to.delete(c.dataset.anto); annDraw(); }));
    if (g("anpf")) g("anpf").onchange = async () => { keep(); const f = g("anpf").files[0]; if (!f) return; try { F.photo = await shrink(f); } catch (e) { RB.toast(e.message); } annDraw(); };
    if (g("anpx")) g("anpx").onclick = () => { keep(); F.photo = ""; annDraw(); };
    if (g("anmore")) g("anmore").onclick = () => { keep(); histN += 20; annDraw(); };
    if (g("annew")) g("annew").onclick = () => { keep(); F.id = null; annDraw(); };
    const byId = (id) => (D.ann || []).find((a) => a.id === id);
    const fill = (a, again) => {
      const t = a.to && a.to.length ? new Set(a.to) : new Set(people.map((p) => p.uid));
      F = { id: again ? null : a.id, title: a.title || "", body: a.body || "", photo: photoUrl(a), till: again ? 7 : "pick", tillAt: again ? 0 : a.till, to: t, notify: again ? false : !!a.notify };
      annDraw(); g("ant").focus();
    };
    $m().querySelectorAll("[data-aned]").forEach((b) => (b.onclick = () => fill(byId(b.dataset.aned), false)));
    $m().querySelectorAll("[data-anag]").forEach((b) => (b.onclick = () => fill(byId(b.dataset.anag), true)));
    $m().querySelectorAll("[data-anrm]").forEach((b) => (b.onclick = () => annPut(b.dataset.anrm, { removedAt: Date.now(), removedBy: RB.uidOf(), removedByName: me().name || "" }).then(annDraw)));
    g("anpost").onclick = async () => {
      keep();
      const title = F.title.trim(), till = tillAt(F);
      if (!title) { RB.toast("Write a short title"); g("ant").focus(); return; }
      if (!F.to.size) { RB.toast("Pick who it goes to"); return; }
      if (!(till > Date.now())) { RB.toast("Pick a date from today on"); return; }
      const everyone = people.every((p) => F.to.has(p.uid));
      const data = { title, body: F.body.trim(), to: everyone ? [] : Array.from(F.to), till, notify: !!F.notify, updatedAt: Date.now() };
      g("anpost").disabled = true;
      try {
        if (F.id) await annPut(F.id, Object.assign(data, { photo: F.photo || null }), true);
        else await annPut(null, Object.assign(data, { photo: F.photo || null, at: Date.now(), byUid: RB.uidOf(), byName: me().name || "", seen: {}, removedAt: 0 }), true);
        RB.toast(F.id ? "Saved" : "📢 Posted");
        F = blank(); annDraw();
      } catch (e) { g("anpost").disabled = false; RB.alertBox("Couldn't save: " + esc(e.message || e)); }
    };
  }
  /** Writes one announcement (photo as a Blob, like a Timeline photo). */
  async function annPut(id, data, photo) {
    const loc = Object.assign({}, data);
    if (RB.DEMO) {
      if (!id) { D.ann = (D.ann || []).concat(Object.assign({ id: "a" + Date.now() }, loc)); }
      else D.ann = D.ann.map((a) => (a.id === id ? Object.assign({}, a, loc) : a));
      return;
    }
    const fs = firebase.firestore, col = RB.tref().collection("announce");
    if (photo) data.photo = data.photo ? fs.Blob.fromBase64String(data.photo) : null;
    if (id) await col.doc(id).set(data, { merge: true }); else await col.add(data);
  }
  /** A photo from the computer, made small enough for one Firestore document (as the phone does). */
  const shrink = RB.shrink = (file, max = 1280) => new Promise((ok, bad) => {
    const r = new FileReader(); r.onerror = () => bad(new Error("Couldn't read the photo."));
    r.onload = () => { const im = new Image(); im.onerror = () => bad(new Error("This file is not a photo.")); im.onload = () => {
      const k = Math.min(1, max / Math.max(im.width, im.height)), c = document.createElement("canvas"); c.width = Math.round(im.width * k); c.height = Math.round(im.height * k);
      const x = c.getContext("2d"); x.fillStyle = "#fff"; x.fillRect(0, 0, c.width, c.height); x.drawImage(im, 0, 0, c.width, c.height); ok(c.toDataURL("image/jpeg", 0.7).split(",")[1]); }; im.src = r.result; };
    r.readAsDataURL(file);
  });

  // ------------------------------------------------------------------ Follow-up task for many people
  /** 0 = Off, else minutes before his deadline (the phone's Remind me before set). */
  const BEFORE = [[10, "10 min"], [30, "30 min"], [60, "1 hour"], [180, "3 hours"], [1440, "1 day"]];
  let M = null;
  function multiFu(from) {
    M = { from: from || "", title: "", photos: [], voice: null, rec: null, day: null, at: null, cal: null, urgent: false, proof: false, before: [], to: new Set() };
    mfDraw();
  }
  function mfDraw() {
    const T = RB.tp, now = Date.now(), today = sod(now);
    const people = active().filter((m) => m.uid !== RB.uidOf()).sort((a, b) => first(a.name).localeCompare(first(b.name)));
    const picked = people.filter((p) => M.to.has(p.uid));
    const offFor = (d) => picked.filter((p) => T && T.isOff(p.uid, d));
    const dayOk = (d) => d >= today && (!picked.length || offFor(d).length < picked.length);
    const all = people.length && people.every((p) => M.to.has(p.uid));
    // Times: 30-minute steps across the picked people's duty hours (union); passed ones hidden today.
    const span = picked.length && T ? picked.map((p) => T.tt(p.uid)).reduce((a, t) => ({ start: Math.min(a.start, t.start), end: Math.max(a.end, t.end) }), { start: 1440, end: 0 }) : { start: 540, end: 1260 };
    const slots = (d) => { const out = []; for (let x = span.start; x <= span.end; x += 30) { const at = d + x * 60000; if (at > now) out.push(at); } return out; };
    const calHtml = () => {
      const base = new Date(M.cal || M.day || today), y = base.getFullYear(), mo = base.getMonth(), n = new Date(y, mo + 1, 0).getDate(), lead = new Date(y, mo, 1).getDay();
      let cells = ["S", "M", "T", "W", "T", "F", "S"].map((d) => `<span class="mc-wd">${d}</span>`).join("") + "<span></span>".repeat(lead);
      for (let d = 1; d <= n; d++) { const t = new Date(y, mo, d).getTime(), ok = dayOk(t) && slots(t).length;
        cells += `<button class="mc-d ${M.day === t ? "on" : ""} ${t === today ? "tdy" : ""}" data-mfday="${t}" ${ok ? "" : "disabled"} aria-label="${dayL(t)}">${d}</button>`; }
      return `<div class="mcal"><div class="mc-h"><button class="link" data-mfcal="-1" aria-label="Last month">‹</button><b>${base.toLocaleDateString("en-GB", { month: "long", year: "numeric" })}</b><button class="link" data-mfcal="1" aria-label="Next month">›</button></div><div class="mc-g">${cells}</div></div>`;
    };
    const off = M.day ? offFor(M.day) : [];
    const outHours = M.at && T ? picked.filter((p) => { const t = T.tt(p.uid), x = (M.at - sod(M.at)) / 60000; return !off.includes(p) && (x < t.start || x > t.end); }) : [];
    const sw = (k, t, sub) => `<div class="an-sw"><span><b>${t}</b>${sub ? `<small>${sub}</small>` : ""}</span><button class="sw ${M[k] ? "on" : ""}" role="switch" aria-checked="${!!M[k]}" aria-label="${t}" data-mfsw="${k}"></button></div>`;
    // 15 Dec (PHONE32) A date is optional: picked = everyone's deadline, none = each person picks his own.
    const ok = M.title.trim() && M.to.size && (!M.at || M.at > now) && !M.rec;
    $m().innerHTML = `<div class="back"><div class="dlg wide an-dlg"><div class="an-h"><b style="font-size:19px">Follow-up task for many people</b><button class="link an-x" id="mfx" aria-label="Close">✕</button></div>
      <div class="sub">Each person gets their own task. You get one follow-up per person on your phone (${M.to.size || "no one"} picked = ${M.to.size} follow-up${M.to.size === 1 ? "" : "s"}).${M.from ? " · " + esc(M.from) : ""}</div>
      <div class="an-cols"><div class="an-c"><div class="lbl">TASK</div><textarea id="mft" rows="3" placeholder="What will be done" aria-label="What will be done">${esc(M.title)}</textarea>
        <div class="an-att">${M.photos.map((p, i) => `<span class="an-thumb"><img src="data:image/jpeg;base64,${p}" alt="Photo ${i + 1}"><button data-mfpx="${i}" aria-label="Remove photo">✕</button></span>`).join("")}
          ${M.voice ? `<span class="pk on">🎤 Voice note · ${Math.round(M.voice.ms / 1000)} s <button class="link" id="mfvx" aria-label="Remove voice note">✕</button></span>` : ""}
          <label class="pk" style="cursor:pointer">📷 Photo<input type="file" accept="image/*" multiple id="mfpf" hidden></label>
          ${M.voice ? "" : M.rec ? `<button class="pk on mf-rec" id="mfvs">⏹ Stop · recording</button>` : `<button class="pk" id="mfv">🎤 Voice note</button>`}</div>
        <div class="lbl">Deadline · pick one, or leave empty</div>
        <div class="sub" style="margin-top:4px">${M.at ? "📌 " + esc(RB.fmtWhen(M.at)) + " becomes everyone's deadline. They can only ask for more time." : "👤 No date: each person picks his own deadline."}${M.day ? ` <button class="link" id="mfnod">✕ No date</button>` : ""}</div>
        ${M.to.size ? calHtml() : '<div class="sub" style="margin-top:6px">Pick people first.</div>'}
        ${M.day ? `<div class="lbl">TIME</div><select id="mfat" aria-label="Pick a time"><option value="">Pick a time</option>${slots(M.day).map((t) => `<option value="${t}" ${M.at === t ? "selected" : ""}>${clk(t)}</option>`).join("")}</select>` : ""}
        ${off.length ? `<div class="an-warn">⚠ ${off.map((p) => esc(first(p.name))).join(", ")} ${off.length === 1 ? "is" : "are"} off on ${dayL(M.day)} (off day or holiday). Pick another date, or untick ${off.length === 1 ? "him" : "them"}.</div>` : ""}
        ${outHours.length ? `<div class="an-warn">⚠ ${clk(M.at)} is outside the duty hours of ${outHours.map((p) => esc(first(p.name))).join(", ")}.</div>` : ""}
        ${sw("urgent", "Urgent")}${sw("proof", "Done only with a photo")}
        <div class="an-sw" style="display:block"><b>Remind me before the deadline</b><div style="margin-top:6px">${BEFORE.map(([v, l]) => `<button class="pk ${M.before.includes(v) ? "on" : ""}" data-mfbf="${v}">${l}</button>`).join("")}</div></div>
      </div>
      <div class="an-c"><div class="lbl">GIVE TO</div><div class="an-ppl"><label class="all"><input type="checkbox" id="mfall" ${all ? "checked" : ""}> Select all <span class="d">${M.to.size} of ${people.length} picked</span></label>
        ${people.map((p) => `<label><input type="checkbox" data-mfto="${p.uid}" ${M.to.has(p.uid) ? "checked" : ""}> ${esc(first(p.name))}<span class="d">${esc((RB.seatOfUid(p.uid) || {}).designation || "")}</span></label>`).join("")}</div></div></div>
      <div class="an-ft"><span class="sp"></span><button class="link" id="mfc">Cancel</button><button class="btnp" id="mfgo" ${ok ? "" : "disabled"}>Give to ${M.to.size} ${M.to.size === 1 ? "person" : "people"}</button></div></div></div>`;
    const g = (id) => document.getElementById(id), tx = g("mft");
    urIn(tx);
    tx.oninput = () => { M.title = tx.value; g("mfgo").disabled = !(M.title.trim() && M.to.size && (!M.at || M.at > Date.now()) && !M.rec); };
    const re = (fn) => (e) => { if (e && e.preventDefault) e.preventDefault(); M.title = tx.value; fn(e); mfDraw(); };
    g("mfx").onclick = g("mfc").onclick = () => { stopRec(true); close(); };
    if (g("mfnod")) g("mfnod").onclick = re(() => { M.day = null; M.at = null; });
    $m().querySelectorAll("[data-mfday]").forEach((b) => (b.onclick = re(() => { M.day = Number(b.dataset.mfday); M.at = null; })));
    $m().querySelectorAll("[data-mfcal]").forEach((b) => (b.onclick = re(() => { const x = new Date(M.cal || M.day || Date.now()); M.cal = new Date(x.getFullYear(), x.getMonth() + Number(b.dataset.mfcal), 1).getTime(); })));
    if (g("mfat")) g("mfat").onchange = re(() => (M.at = Number(g("mfat").value) || null));
    $m().querySelectorAll("[data-mfsw]").forEach((b) => (b.onclick = re(() => (M[b.dataset.mfsw] = !M[b.dataset.mfsw]))));
    $m().querySelectorAll("[data-mfbf]").forEach((b) => (b.onclick = re(() => { const v = Number(b.dataset.mfbf); M.before = M.before.includes(v) ? M.before.filter((x) => x !== v) : M.before.concat(v); })));
    g("mfall").onchange = re(() => { M.to = g("mfall").checked ? new Set(people.map((p) => p.uid)) : new Set(); if (M.day && !dayOk(M.day)) { M.day = null; M.at = null; } });
    $m().querySelectorAll("[data-mfto]").forEach((c) => (c.onchange = re(() => { if (c.checked) M.to.add(c.dataset.mfto); else M.to.delete(c.dataset.mfto); })));
    g("mfpf").onchange = async () => { M.title = tx.value; for (const f of Array.from(g("mfpf").files).slice(0, 4)) { try { M.photos.push(await shrink(f)); } catch (e) { RB.toast(e.message); } } mfDraw(); };
    $m().querySelectorAll("[data-mfpx]").forEach((b) => (b.onclick = re(() => M.photos.splice(Number(b.dataset.mfpx), 1))));
    if (g("mfvx")) g("mfvx").onclick = re(() => (M.voice = null));
    if (g("mfv")) g("mfv").onclick = (e) => { e.preventDefault(); M.title = tx.value; startRec(); };
    if (g("mfvs")) g("mfvs").onclick = (e) => { e.preventDefault(); M.title = tx.value; stopRec(false); };
    g("mfgo").onclick = async () => { g("mfgo").disabled = true; try { const n = await mfGive(); close(); RB.toast(`Given to ${n} ${n === 1 ? "person" : "people"}`); RB.render(); } catch (e) { g("mfgo").disabled = false; RB.alertBox("Couldn't give: " + esc(e.message || e)); } };
  }
  /** 🎤 in the browser: up to 2 minutes, kept as the browser records it (Opus); the phone plays it on the Timeline. */
  async function startRec() {
    try {
      const st = await navigator.mediaDevices.getUserMedia({ audio: true });
      const type = ["audio/mp4", "audio/webm;codecs=opus", "audio/webm"].find((t) => window.MediaRecorder && MediaRecorder.isTypeSupported(t)) || "";
      const r = new MediaRecorder(st, type ? { mimeType: type } : undefined), parts = [], t0 = Date.now();
      r.ondataavailable = (e) => e.data && e.data.size && parts.push(e.data);
      r.onstop = async () => { st.getTracks().forEach((x) => x.stop()); if (r._cancel || !M) return; const b = new Blob(parts, { type: r.mimeType });
        const buf = new Uint8Array(await b.arrayBuffer()); let s = ""; for (let i = 0; i < buf.length; i += 32768) s += String.fromCharCode.apply(null, buf.subarray(i, i + 32768));
        M.voice = { b64: btoa(s), ms: Date.now() - t0, type: r.mimeType }; M.rec = null; mfDraw(); };
      r.start(); M.rec = r; mfDraw();
      setTimeout(() => { if (M && M.rec === r) stopRec(false); }, 120000);
    } catch (e) { RB.toast("The microphone is off for this website"); }
  }
  function stopRec(cancel) { if (M && M.rec) { M.rec._cancel = cancel; try { M.rec.stop(); } catch (e) { /* stopped */ } if (cancel) M.rec = null; } }
  /** One task per person, the same words, photos and voice note; webFu tells the giver's phone to make the follow-ups. */
  async function mfGive() {
    const by = me(), uid = RB.uidOf(), now = Date.now(), his = !M.at, due = his ? 0 : M.at;
    const n = (M.photos.length + (M.voice ? 1 : 0));
    const ev = "Given by " + first(by.name) + " · 🌐 Website" + (his ? " · he picks his deadline" : " · 📅 Deadline " + RB.fmtWhen(M.at));
    const ids = [];
    for (const to of M.to) {
      const extra = { deadline: M.at || 0, urgent: M.urgent, dateBy: his ? "his" : "giver", due, firstDue: due, status: his ? "sent" : "dated", photoProof: M.proof,
        webFu: true, fuBefore: M.before.slice().sort((a, b) => a - b), events: [{ at: now, text: ev }],
        nPhoto: M.photos.length, nVoice: M.voice ? 1 : 0, nBy: n ? { [uid]: n } : {}, lastMsgAt: n ? now : 0, lastMsgBy: n ? uid : "", lastMsgText: M.voice ? "🎤 Voice note" : M.photos.length ? "📷 Photo" : "" };
      const id = await RB.Store.task(uid, to, M.title, due, extra);
      ids.push(id);
      if (!n || RB.DEMO) continue;
      const t = D.tasks.find((x) => x.id === id), viewers = (t && t.viewers) || Array.from(new Set([uid, to].concat((RB.member(to) || {}).managers || [], by.managers || [])));
      const fs = firebase.firestore, ref = RB.tref().collection("tasks").doc(id), b = fs().batch();
      M.photos.forEach((p, i) => b.set(ref.collection("msgs").doc(), { at: now + i, fromUid: uid, fromName: by.name, kind: "photo", tag: "brief", text: "", durMs: 0, viewers, wave: "", web: true, data: fs.Blob.fromBase64String(p) }));
      if (M.voice) b.set(ref.collection("msgs").doc(), { at: now + M.photos.length, fromUid: uid, fromName: by.name, kind: "voice", tag: "brief", text: "", durMs: M.voice.ms, viewers, wave: "", web: true, mime: M.voice.type, data: fs.Blob.fromBase64String(M.voice.b64) });
      await b.commit();
    }
    return ids.length;
  }

  // ------------------------------------------------------------------ wiring
  RB.ann = { can, open: annOpen, homeHtml, homeBind, home, topWeek, topList, multiFu, HOME_DEF };
  // Demo: two live ones and history, so the window has something to show.
  if (RB.DEMO) {
    const t0 = Date.now();
    D.ann = [
      { id: "da1", title: "New leave form from 1 January", body: "Use the new leave form from 1 January. Ask the office for copies.", to: [], till: t0 + 25 * DAY, at: t0 - 3 * DAY, byUid: "owner", byName: "Jahanzaib", seen: {}, removedAt: 0, notify: false },
      { id: "da2", title: "Salary day moved to 1st of every month", body: "", to: [], till: t0 - 7 * DAY, at: t0 - 14 * DAY, byUid: "owner", byName: "Jahanzaib", seen: {}, removedAt: 0, notify: true },
    ];
  }
  document.addEventListener("click", (e) => { const b = e.target.closest && e.target.closest("[data-multifu]"); if (b) { e.preventDefault(); multiFu(b.dataset.multifu); } });
  setInterval(topSave, 20000);
  RB._annStart = Date.now();
  setTimeout(topSave, 35000);
})();
