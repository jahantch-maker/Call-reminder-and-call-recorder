/* Rafiq Builders portal · core: shared data, sign-in, permissions, seats and the one place that writes to Firebase.
 * Every page reads window.RB. ?demo shows sample data (nothing is read or saved); ?demo&as=m3 previews a staff view.
 */
(function () {
  "use strict";
  const RB = (window.RB = { D: { demands: [], matTasks: [], vendors: [], contractors: [], conIn: [], plot: [], plotTasks: [], plotSop: null, plotSopX: null, plotSopV: [], holidays: null, me: null, team: null, members: [], seats: [], docs: [], reading: {}, changelog: [], tasks: [], own: {}, reasons: null, cfg: null, meetings: [], points: [], desig: null, dossier: {}, days: {} }, S: {}, DEMO: /[?&]demo\b/.test(location.search) });
  const D = RB.D;
  const DAY = 86400000;
  RB.DAY = DAY;
  let db = null, teamRef = null, uid = null;

  // ------------------------------------------------------------------ small helpers
  /** N4 A voice note, document or video attached on the phone (kept in Storage): player or link. "" for other messages. */
  RB.fileMsg = (m) => {
    if (!m || !m.fname || m.data) return "";
    const e = RB.esc, kb = (b) => (b >= 1048576 ? (b / 1048576).toFixed(1) + " MB" : Math.max(1, Math.round((b || 0) / 1024)) + " KB");
    const wa = m.via === "whatsapp" ? '<span class="grey"> · ↪ from WhatsApp</span>' : "";
    if (!m.url) return `<span class="grey">${m.kind === "video" ? "🎬" : m.kind === "voice" ? "🎤" : "📄"} ${e(m.fname)} · still uploading from the phone</span>${wa}`;
    const u = e(m.url);
    if (m.kind === "voice") return `🎤 Voice note${wa}<audio class="rbfile" controls preload="none" src="${u}"></audio>`;
    if (m.kind === "video") return `🎬 ${e(m.fname)} · ${kb(m.size)}${wa}<video class="rbfile" controls preload="none" src="${u}"></video>`;
    return `<a class="rbfile" href="${u}" target="_blank" rel="noopener">📄 ${e(m.fname)} · ${kb(m.size)}</a>${wa}`;
  };
  RB.esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  // v0.49.4 Full names everywhere (owner's rule): "first" now gives the whole name.
  RB.first = (n) => String(n || "").trim().replace(/\s+/g, " ") || "Member";
  /** A plot step's time, made from the sheet's Timer type + Days / Hours (column F is gone, locked 23 Nov): "2 working hours". */
  RB.stepTime = (s) => {
    if (!s) return "";
    const n = /working hours/i.test(s.timer || "") ? s.hours : /working days/i.test(s.timer || "") ? s.days : null;
    if (!(n > 0)) return "";
    return n + (/hours/i.test(s.timer) ? " working hour" : " working day") + (n === 1 ? "" : "s");
  };
  RB.fmtDay = (t) => new Date(t).toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short" });
  /** 5 Dec: "Sun 6 Dec, 9:00 am → Sun 6 Dec, 5:30 pm" says the date once (same as the phone Timeline). */
  RB.oneDate = (s) => String(s || "").replace(/(^|[·→(] )([^·→(),]+), (\d{1,2}:\d{2}\s?[ap]\.?m\.?) → \2, /gi, "$1$2, $3 → ");
  RB.fmtShort = (t) => new Date(t).toLocaleDateString("en-GB", { day: "numeric", month: "short" });
  RB.fmtWhen = (t) => RB.fmtDay(t) + ", " + new Date(t).toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" });
  RB.gkey = (g) => String(g || "").trim().toLowerCase();
  RB.uidOf = () => uid;
  RB.tref = () => teamRef;
  RB.id = () => "x" + Date.now().toString(36) + Math.random().toString(36).slice(2, 6);

  /** v0.50 Light / Dark / Same as device. Remembered in this browser at once and saved on the person's own users row so it follows them. */
  RB.theme = (() => {
    const KEY = "rb_theme"; let pref = "auto";
    try { pref = localStorage.getItem(KEY) || "auto"; } catch (e) {}
    const mq = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
    const apply = () => { document.documentElement.dataset.theme = pref === "dark" || (pref === "auto" && mq && mq.matches) ? "dark" : "light"; };
    if (mq && mq.addEventListener) mq.addEventListener("change", apply);
    const keep = () => { try { localStorage.setItem(KEY, pref); } catch (e) {} };
    apply();
    return {
      get: () => pref,
      set(p) { pref = p; keep(); apply(); if (!RB.DEMO && db && uid) db.collection("users").doc(uid).set({ portalTheme: p }, { merge: true }).catch(() => {}); },
      pull(v) { if (v && v !== pref && ["light", "dark", "auto"].includes(v)) { pref = v; keep(); apply(); } },
    };
  })();

  // ------------------------------------------------------------------ switches and access
  // [key, title, subtitle, default]. 27 Nov: "Approve people waiting to join" and "See money details" gone (nothing read them).
  RB.APP_SW = [
    ["approveExt", "Approve extension requests", "From his own people", true],
    ["seeNumbers", "See how my people are doing", "Late and due-today counts", false],
    ["seeDay", "See own people's day", "People below him in the chart", true],
    ["giveAll", "Give tasks to everyone", "Every seat, owners too", true],   // 22 Dec (PHONE39) on for everyone unless switched off
    ["giveDown", "Give tasks down his branch", "", true],
    ["giveSide", "Give tasks sideways", "Colleagues with the same head", true],
    ["callRec", "Call recording", "Stays on his phone", true],   // 11 Dec (PHONE16) on for everyone unless switched off
    ["sms", "Text messages", "His own SMS follow-ups on the phone", false],
    ["fuBefore", "Remind before his deadline", "Follow-ups to a team member", true],
    ["fuFree", "See team member's free slots", "When giving a follow-up", false],
    ["popupHours", "Can change after-call popup hours", "His “Only in duty hours” switch", true],
    ["quietHours", "Can change quiet hours", "His “Quiet hours” switch", true],
    ["openPlot", "New plot file button on his phone", "Shows “New plot file” under ＋ on his phone", false],
    ["meetPoint", "New point for next meeting on his phone", "Shows “New point for next meeting” under ＋ on his phone", true],
    ["storeDemand", "New demand button on his phone", "Shows “New demand” (store material) under ＋ on his phone", false],
    ["giveCon", "Give tasks to contractors", "Contractors show after the team when he picks a person", false],
    ["people", "People tab on his phone", "Shows the People tab in his phone's bottom bar", false],
    ["seeHealth", "See phone health", "Team › People: each phone's permissions", false],
    ["seeRules", "See Rules", "Settings › Rules: how every rule works", false],
  ];
  /** 27 Nov: the website's other settings per person (perms.set). Same keys and defaults as the phone (WebRules.kt). */
  RB.DEF_SET = {
    noDate: 240, smsMin: 120, locked: true, freeExt: 0, urgHours: 2, urgTimes: 3, urgStyle: "normal",
    dos1On: true, dos1Min: -60, dos2On: true, dos2Min: 0, rev1On: true, rev1Min: -480, rev2On: true, rev2Min: -180,
    n_plotNew: "full", n_plotDue: "full", plotHeadsMin: 60, n_plotHeads: "normal", n_plotWait: "normal", n_plotFollow: "normal", n_matNew: "normal", n_matDue: "normal", n_matNewU: "full", n_matDueU: "full", n_newTask: "normal",
    n_mention: "normal", n_noDate: "normal", n_doneCheck: "normal", n_extend: "normal", n_timeline: "normal", n_dossier: "normal", myDue: "full",
    remStyle: "full", remSecs: 15, remRepeat: true,
  };
  const DEF_SET = RB.DEF_SET;
  RB.SECTIONS = [["app", "Team Performance"], ["meetings", "Meetings"], ["team", "Team"], ["plot", "Plot files"], ["material", "Material"], ["contractors", "Contractors"], ["docs", "Documents"], ["settings", "Settings"], ["announce", "Announcements"]];
  const DEF_APP = {}; RB.APP_SW.forEach((s) => (DEF_APP[s[0]] = s[3]));
  /** v0.50 Portal pages and the tabs inside Team and Settings. App view is On/Off ("none"/"view") with a "how far" scope. */
  RB.TEAM_TABS = [["people", "People"], ["chart", "Chart"], ["desig", "Departments & designations"], ["timetables", "Timetables"]];
  RB.SET_TABS = [["red", "Red lines"], ["steps", "Meetings"], ["ranking", "Ranking"], ["docs", "Reading deadline"], ["perf", "Team Performance"]];
  RB.SCOPES = [["own", "Own only"], ["team", "Own + team below"], ["all", "Whole RB"]];
  const DEF_PORTAL = { app: "none", appScope: "own", meetings: "none", team: "none", teamTabs: RB.TEAM_TABS.map((t) => t[0]), docs: "view", settings: "none", plot: "none", oldPlot: "none", material: "none", contractors: "none", dossier: "none", announce: "none", settingsTabs: [] };
  /** Access checks made before this moment do not count: the new settings (how far, tab ticks) need one look from the owner. */
  RB.CHECK_AFTER = Date.parse("2026-11-01T19:00:00Z");
  RB.isChecked = (d) => !!d && (d.checkedAt || 0) > RB.CHECK_AFTER;
  const COLORS = ["lil", "blu", "yel", "peach"];
  RB.colorOf = (i) => "var(--" + COLORS[i % 4] + ")";

  const SEED_DESIG = [
    { name: "GM", app: { seeNumbers: true }, portal: { app: "view", meetings: "view", team: "view", docs: "view", settings: "none" } },
    { name: "Site Manager", app: {}, portal: { app: "view" } },
    { name: "Admin", app: { seeNumbers: true }, portal: {} },
    { name: "Surveyor", app: {}, portal: {} },
    { name: "Store Keeper", app: {}, portal: {} },
  ];
  /** "Owner" is a normal designation (for the company's owners); the app owner is a separate role on a seat. */
  const OWNER_DESIG = (() => { const app = {}; RB.APP_SW.forEach((x) => (app[x[0]] = true)); return { name: "Owner", app, portal: { app: "view", appScope: "all", meetings: "edit", team: "edit", docs: "edit", settings: "edit", settingsTabs: RB.SET_TABS.map((t) => t[0]) } }; })();
  RB.desigList = () => { const l = D.desig && D.desig.list && D.desig.list.length ? D.desig.list : SEED_DESIG; return l.some((d) => d.name === "Owner") ? l : l.concat([OWNER_DESIG]); };
  /** v0.49.4 Departments come from one list (no typing per seat). Until it is saved, the ones already typed on seats. */
  RB.deptList = () => {
    const saved = D.desig && Array.isArray(D.desig.depts) ? D.desig.depts : null;
    const l = saved || Array.from(new Set(D.seats.map((s) => String(s.dept || "").trim()).filter(Boolean)));
    return l.slice().sort((a, b) => a.localeCompare(b));
  };
  RB.desigOf = (name) => RB.desigList().find((d) => d.name === name);
  RB.desigColor = (name) => { const i = RB.desigList().findIndex((d) => d.name === name); return RB.colorOf(i < 0 ? 0 : i); };

  /** What a seat can do: designation defaults, then the owner's changes for that person. Owners can do everything. */
  RB.effective = (seat) => {
    if (!seat) return { app: DEF_APP, portal: DEF_PORTAL, set: DEF_SET, changed: {}, owner: false };
    const owner = seat.role === "owner";
    const ds = RB.desigOf(seat.designation) || { app: {}, portal: {} };
    const ov = seat.override || {};
    const app = Object.assign({}, DEF_APP, ds.app || {}, ov.app || {});
    const portal = Object.assign({}, DEF_PORTAL, ds.portal || {}, ov.portal || {});
    const set = Object.assign({}, DEF_SET, ds.set || {}, ov.set || {});
    // 28 Nov (B5) Which phone settings the office locks (🔒) or leaves as his choice (📱).
    const lock = Object.assign({}, RB.DEF_LOCK || {}, ds.lock || {}, ov.lock || {});
    if (owner) { Object.keys(app).forEach((k) => (app[k] = true)); RB.SECTIONS.forEach(([k]) => (portal[k] = k === "app" ? "view" : "edit")); portal.appScope = "all"; portal.teamTabs = RB.TEAM_TABS.map((t) => t[0]); portal.settingsTabs = RB.SET_TABS.map((t) => t[0]); }
    const changed = {};
    Object.keys(ov.app || {}).forEach((k) => { if ((ov.app[k]) !== (Object.assign({}, DEF_APP, ds.app || {})[k])) changed["app." + k] = 1; });
    Object.keys(ov.portal || {}).forEach((k) => { if (JSON.stringify(ov.portal[k]) !== JSON.stringify(Object.assign({}, DEF_PORTAL, ds.portal || {})[k])) changed["portal." + k] = 1; });
    Object.keys(ov.set || {}).forEach((k) => { if (JSON.stringify(ov.set[k]) !== JSON.stringify(Object.assign({}, DEF_SET, ds.set || {})[k])) changed["set." + k] = 1; });
    Object.keys(ov.lock || {}).forEach((k) => { if (ov.lock[k] !== Object.assign({}, RB.DEF_LOCK || {}, ds.lock || {})[k]) changed["lock." + k] = 1; });
    return { app, portal, set, lock, changed, owner };
  };
  RB.defaultsOf = (name) => { const ds = RB.desigOf(name) || { app: {}, portal: {} }; return { app: Object.assign({}, DEF_APP, ds.app || {}), portal: Object.assign({}, DEF_PORTAL, ds.portal || {}), set: Object.assign({}, DEF_SET, ds.set || {}), lock: Object.assign({}, RB.DEF_LOCK || {}, ds.lock || {}) }; };
  RB.countOn = (name) => Object.values(RB.defaultsOf(name).app).filter(Boolean).length;

  const seatOfUid = (u) => D.seats.find((s) => s.uid === u && s.status === "filled");
  RB.seatOfUid = seatOfUid;
  RB.isOwner = () => !!(D.team && D.team.ownerUid === uid) || (D.me && D.me.role === "owner");
  /** none | view | edit for one portal section, for the person using the page. */
  RB.level = (sec) => {
    if (RB.isOwner()) return "edit";
    const s = seatOfUid(uid);
    if (s) return RB.effective(s).portal[sec] || "none";
    return (D.me && D.me.perms && D.me.perms.portal && D.me.perms.portal[sec]) || "none";
  };
  RB.canEdit = (sec) => RB.level(sec) === "edit";
  /** 27 Nov One of the person's own Access switches on the website (See phone health, See Rules); owners always. */
  RB.mySwitch = (k) => RB.isOwner() || (() => { const s = seatOfUid(uid); return !!(s && RB.effective(s).app[k]); })();
  /** The signed-in person's resolved portal settings (owners: everything). */
  RB.portalOf = () => { if (RB.isOwner()) return RB.effective({ role: "owner" }).portal; const s = seatOfUid(uid); return s ? RB.effective(s).portal : Object.assign({}, DEF_PORTAL, (D.me && D.me.perms && D.me.perms.portal) || {}); };
  /** How far the person sees in App view and the People list: own | team | all. */
  RB.scope = () => (RB.isOwner() ? "all" : RB.portalOf().appScope || "own");
  /** Tabs of Team and Settings this person may open. Access is for owners only; Updates and Appearance are for everyone. */
  RB.teamTabs = () => (RB.isOwner() ? RB.TEAM_TABS.map((t) => t[0]).concat("access") : RB.level("team") === "none" ? [] : (RB.portalOf().teamTabs || []));
  RB.settingsTabs = () => (RB.isOwner() ? RB.SET_TABS.map((t) => t[0]) : RB.level("settings") === "none" ? [] : (RB.portalOf().settingsTabs || []));
  /** 29 Nov "Set dossiers": owners, and people the office turned it on for, set everyone's dossier in Team › Dossier. */
  RB.canDossier = () => RB.isOwner() || RB.level("dossier") === "edit";
  RB.anyAccess = () => RB.SECTIONS.some(([k]) => RB.level(k) !== "none") || RB.canDossier();

  // ------------------------------------------------------------------ the chart
  /** v0.49.4 Owners board: seats with the "Owner" designation at the top sit together; reporting to "@owners" means to all of them. */
  RB.OWNERS = "@owners";
  RB.isBoardOwner = (s) => !!(s && !s.virtual && s.designation === "Owner" && (!s.reportsTo || (s.reportsTo !== RB.OWNERS && !D.seats.some((x) => x.id === s.reportsTo))));
  RB.boardOwners = () => D.seats.filter(RB.isBoardOwner);
  const BOARD = { id: "@owners", name: "All owners", status: "filled", virtual: true, designation: "Owner", reportsTo: "", uid: "" };
  RB.seat = (id) => (id === RB.OWNERS ? (RB.boardOwners().length ? BOARD : undefined) : D.seats.find((s) => s.id === id));
  RB.holderName = (s) => (s && s.status === "filled" ? s.name || RB.first(s.gmail) : s && s.invited && s.name ? s.name + " (invited)" : "Empty seat");
  RB.headOf = (s) => (s && s.reportsTo ? RB.seat(s.reportsTo) : null);
  // v0.49.3 The app owner sits in the chart like anyone (he is the GM; the company owners are above him).
  RB.children = (id) => { const own = RB.isBoardOwner(D.seats.find((x) => x.id === id)); return D.seats.filter((s) => s.reportsTo === id || (own && s.reportsTo === RB.OWNERS)); };
  RB.descendants = (id) => { const out = []; const walk = (x) => RB.children(x).forEach((c) => { out.push(c); walk(c.id); }); walk(id); return out; };
  RB.chainOf = (s) => { const out = []; let h = RB.headOf(s), n = 0; while (h && n++ < 20) { if (h.virtual) { out.push(...RB.boardOwners()); break; } out.push(h); h = RB.headOf(h); } return out; };
  RB.wouldLoop = (seatId, newHead) => { if (!newHead) return false; if (newHead === seatId) return true; if (newHead === RB.OWNERS) return RB.isBoardOwner(RB.seat(seatId)); return RB.descendants(seatId).some((d) => d.id === newHead); };
  RB.owners = () => D.seats.filter((s) => s.role === "owner");
  /** Whom a person may give tasks to (their own branch, colleagues with the same head, and the extras the owner added). */
  RB.canGiveTo = (s) => {
    if (!s) return [];
    if (s.role === "owner") return D.seats.filter((x) => x.id !== s.id);
    const e = RB.effective(s).app, set = new Map();
    // 29 Nov "Give tasks to everyone": every seat, owners too; down and sideways then don't matter.
    if (e.giveAll) return D.seats.filter((x) => x.id !== s.id);
    if (e.giveDown) RB.descendants(s.id).forEach((x) => set.set(x.id, x));
    if (e.giveSide) D.seats.filter((x) => x.id !== s.id && x.role !== "owner" && (x.reportsTo || "") === (s.reportsTo || "")).forEach((x) => set.set(x.id, x));
    D.seats.forEach((x) => { if ((x.extraGivers || []).includes(s.id) && x.id !== s.id) set.set(x.id, x); });
    return Array.from(set.values());
  };
  /** Who can see a person's App view: owners, his heads, and anyone the chart lets give him tasks. */
  RB.visibleSeats = () => {
    if (RB.isOwner()) return D.seats.filter((s) => s.status === "filled");
    const sc = RB.scope();
    if (sc === "all") return D.seats.filter((s) => s.status === "filled");
    const me = seatOfUid(uid); if (!me) return [];
    const out = sc === "own" ? [me] : [me].concat(RB.descendants(me.id));
    return out.filter((s) => s.status === "filled");
  };

  // ------------------------------------------------------------------ store (Firebase or demo)
  const COLL = { members: "members", seats: "seats", docs: "docs", changelog: "changelog", tasks: "tasks", meetings: "meetings", points: "points", plotfiles: "plot", plotsopv: "plotSopV", demands: "demands", vendors: "vendors", contractors: "contractors" };
  // WEB10 A save shows at once (Firestore applies it on this page straight away) and the window closes without waiting for the
  // server. If the server refuses it, the change goes back and this message says so.
  // Background writes (seat sync, history lines) stay quiet: the message only follows something the person just did.
  const fire = (p, quiet) => { const by = Date.now() - userAt < 8000 && !quiet; if (by) RB.savedSoon(); p.catch((e) => { console.warn("save", e); if (by) RB.alertBox("Couldn't save: " + RB.esc(e.message || e) + "<br>Please try again."); }); return p; };
  RB.fire = fire;
  RB.Store = {
    async put(coll, id, data, merge, quiet) {
      if (coll === "docs" && !RB.DEMO) { const ex = D.docs.find((x) => x.id === id); coll = (data.type || (ex && ex.type)) === "policy" ? "policies" : "docs"; }
      if (RB.DEMO) {
        RB.savedSoon();
        if (coll === "config") { if (id === "holimport") { D.holimport = data; RB.demoHolImport && RB.demoHolImport(data); return id; } if (id === "holidays") D.holidays = data; else if (id === "store") D.store = data; else if (id === "storeFlow") D.storeFlow = data; else if (id === "waSent") D.waSent = Object.assign({}, D.waSent || {}, data); else if (id === "plotsop") D.plotSop = data; else if (id === "reasons") D.reasons = data; else if (id === "meeting") D.cfg = merge ? Object.assign({}, D.cfg || {}, data) : data; else if (id === "designations") D.desig = merge ? Object.assign({}, D.desig || {}, data) : data; return id; }
        if (coll === "reading") { D.reading[id] = merge ? Object.assign({}, D.reading[id] || {}, data) : data; return id; }
        if (coll === "dossier") { D.dossier[id] = data; return id; }
        const arr = D[COLL[coll]]; const i = arr.findIndex((x) => x.id === id || x.uid === id && coll === "members");
        const key = coll === "members" ? "uid" : "id";
        if (i >= 0) arr[i] = merge ? Object.assign({}, arr[i], data) : Object.assign({ [key]: id }, data);
        else arr.unshift(Object.assign({ [key]: id }, data));
        return id;
      }
      const ref = teamRef.collection(coll).doc(id);
      fire(merge ? ref.set(data, { merge: true }) : ref.set(data), quiet || coll === "changelog");
      if (coll === "policies") fire(reindex(id, Object.assign({}, D.docs.find((x) => x.id === id) || {}, data).shareWith || []));
      return id;
    },
    // Replaces one whole field (a map such as a seat's "override"): a normal merge cannot remove keys inside it.
    async putField(coll, id, field, value) {
      if (RB.DEMO) return RB.Store.put(coll, id, { [field]: value }, true);
      fire(teamRef.collection(coll).doc(id).set({ [field]: value }, { mergeFields: [field] }));
      return id;
    },
    async add(coll, data) { const id = RB.id(); await RB.Store.put(coll, id, data); return id; },
    async del(coll, id) {
      if (coll === "docs" && !RB.DEMO) { const ex = D.docs.find((x) => x.id === id); if (ex && ex.type === "policy") coll = "policies"; }
      if (RB.DEMO) { const arr = D[COLL[coll]]; const key = coll === "members" ? "uid" : "id"; const i = arr.findIndex((x) => x[key] === id); if (i >= 0) arr.splice(i, 1); return; }
      fire(teamRef.collection(coll).doc(id).delete());
      if (coll === "policies") fire(reindex(id, null));
    },
    /** A given task, in the same shape the phone app writes. */
    async task(fromUid, toUid, title, due, extra) {
      const to = RB.member(toUid), me = RB.member(fromUid) || { name: "Owner", managers: [] };
      const now = Date.now();
      const viewers = Array.from(new Set([fromUid, toUid].concat(to.managers || [], me.managers || [])));
      const doc = Object.assign({
        title: title.trim(), fromUid, fromName: me.name, toUid, toName: to.name, toPhone: to.phone || "", viewers,
        createdAt: now, updatedAt: now, deadline: due, urgent: false, dateBy: "giver", due, firstDue: due, status: "dated",
        seenAt: 0, doneAt: 0, checkedAt: 0, moreDue: 0, moreReason: "", moreAt: 0, reason: "", passedTo: "", askAt: 0, stuckAt: 0, stuckText: "",
        lastMsgAt: 0, lastMsgBy: "", lastMsgText: "", photoProof: false, proofAt: 0, deliveredAt: 0, locked: true, freeExt: 0, extCount: 0,
        reminderAt: 0, nPhoto: 0, nVoice: 0, nBy: {}, meeting: false, meetingFrom: "",
        events: [{ at: now, text: "Given by " + RB.first(me.name) + " · 📅 Deadline " + RB.fmtWhen(due) }],
      }, extra || {});
      if (RB.DEMO) { const id = "d" + now + Math.random().toString(36).slice(2, 5); D.tasks.push(Object.assign({ id }, doc)); return id; }
      const ref = teamRef.collection("tasks").doc();
      fire(ref.set(doc));
      return ref.id;
    },
    async addAction(toUid, title, due, fromReason) {
      const me = RB.member(uid) || { name: "Owner" };
      return RB.Store.task(uid, toUid, title, due, { meeting: true, meetingFrom: fromReason || "", events: [{ at: Date.now(), text: "Given by " + RB.first(me.name) + " · 🤝 Meeting · 📅 Deadline " + RB.fmtWhen(due) }] });
    },
    async saveMeeting(m) {
      if (RB.DEMO) { const i = D.meetings.findIndex((x) => x.id === m.id); if (i >= 0) D.meetings[i] = m; else { m.id = m.id || "mt" + Date.now(); D.meetings.unshift(m); } return m.id; }
      const data = Object.assign({}, m); delete data.id;
      const ref = m.id ? teamRef.collection("meetings").doc(m.id) : teamRef.collection("meetings").doc();
      fire(ref.set(data)); m.id = ref.id; return ref.id;
    },
    /** ✎ in the meeting's Read-back: a task given minutes ago gets the right person or date (a fix, not a move). */
    async fixAction(id, toUid, due) {
      const t = D.tasks.find((x) => x.id === id), to = RB.member(toUid), me = RB.member(uid) || { name: "Owner", managers: [] };
      if (!t || !to) return;
      const viewers = Array.from(new Set([t.fromUid, toUid].concat(to.managers || [], me.managers || [])));
      const ev = { at: Date.now(), text: "Fixed in the meeting · " + RB.first(to.name) + " · 📅 Deadline " + RB.fmtWhen(due) };
      const data = { toUid, toName: to.name, toPhone: to.phone || "", viewers, due, firstDue: due, deadline: due, updatedAt: Date.now(), events: (t.events || []).concat(ev) };
      Object.assign(t, data);
      if (!RB.DEMO) fire(teamRef.collection("tasks").doc(id).set(data, { merge: true }));
    },
    async saveConfig(doc, data) { return RB.Store.put("config", doc, data); },
    async msgs(taskId) {
      if (RB.DEMO) return (window.DEMO_DATA && window.DEMO_DATA.msgs[taskId]) || [];
      const s = await teamRef.collection("tasks").doc(taskId).collection("msgs").orderBy("at").get();
      return s.docs.map((d) => Object.assign({ id: d.id }, d.data()));
    },
    /** v0.65.6 Notes, photos and voice notes he added on his own My task (own/{uid}/tasks/{id}/notes). */
    async ownNotes(uid, id) {
      if (RB.DEMO) return (window.DEMO_DATA && window.DEMO_DATA.msgs["own:" + id]) || [];
      const s = await teamRef.collection("own").doc(uid).collection("tasks").doc(String(id)).collection("notes").orderBy("at").get();
      return s.docs.map((d) => Object.assign({ id: "o" + uid + d.id }, d.data()));
    },
    /** 2 Dec Notes, photos and voice notes on his follow-up (own/{uid}/fus/{link}/notes). */
    async fuNotes(uid, link) {
      if (RB.DEMO) return (window.DEMO_DATA && window.DEMO_DATA.msgs["fu:" + link]) || [];
      const s = await teamRef.collection("own").doc(uid).collection("fus").doc(String(link)).collection("notes").orderBy("at").get();
      return s.docs.map((d) => Object.assign({ id: "f" + uid + d.id }, d.data()));
    },
    /** 2 Dec A dossier tick's 📷 photo / 🎤 voice proof (proofs/{uid_block_date_kind}); only the kinds the phone says it sent. */
    async proofs(uid, block, date, kinds) {
      if (RB.DEMO) return (window.DEMO_DATA && window.DEMO_DATA.msgs.proof) || [];
      const docs = await Promise.all(kinds.map((k) => teamRef.collection("proofs").doc(uid + "_" + block + "_" + date + "_" + k).get().catch(() => null)));
      return docs.filter((d) => d && d.exists).map((d) => { const x = d.data(); return { id: "p" + d.id, kind: x.kind, data: x.data, text: x.caption || "", durMs: x.durMs || 0, at: x.at || 0, fromName: (RB.member(uid) || {}).name || "" }; });
    },
  };
  /** Change log: owners read it; nobody can edit or delete a line. */
  // "Saved" chip after a change the person made (not after background writes).
  let userAt = 0, toastT = null;
  ["click", "keydown"].forEach((ev) => document.addEventListener(ev, () => (userAt = Date.now()), true));
  RB.toast = (text) => {
    let t = document.getElementById("toast");
    if (!t) { t = document.createElement("div"); t.id = "toast"; document.body.appendChild(t); }
    t.textContent = text || "Saved"; t.style.bottom = document.getElementById("updbar") ? "92px" : ""; t.classList.add("on");
    clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove("on"), 2000);
  };
  let savedT = null;
  RB.savedSoon = () => { if (Date.now() - userAt > 8000) return; clearTimeout(savedT); savedT = setTimeout(() => RB.toast("Saved"), 250); };
  // The history line never blocks a save: if it can't be written, the change still stands.
  RB.log = (text) => RB.Store.add("changelog", { at: Date.now(), by: uid || "", byName: (D.me && D.me.name) || "Owner", text }).catch((e) => console.warn("log", e));

  RB.member = (u) => D.members.find((m) => m.uid === u) || (D.conMembers || []).find((m) => m.uid === u);

  /** Staff cannot list policies (owners only): config/policyIndex tells each designation which policy ids it may read. */
  async function reindex(id, shareWith) {
    const by = {};
    D.docs.filter((p) => p.type === "policy" && p.id !== id).forEach((p) => (p.shareWith || []).forEach((x) => (by[x] = (by[x] || []).concat(p.id))));
    (shareWith || []).forEach((x) => (by[x] = (by[x] || []).concat(id)));
    await teamRef.collection("config").doc("policyIndex").set({ byDesig: by, updatedAt: Date.now() });
  }

  /** After any seat, chart or access change, rewrite each holder's member row so the phones follow (managers, give-to list, switches). */
  RB.sync = async function () {
    // 7 Dec: the server checks access on these member rows, so they are only ever written from the server's latest seats,
    // members and designations, never from this browser's saved copy (an old copy once took a person's access away).
    if (!RB.DEMO) {
      try {
        const g = { source: "server" };
        const [ss, ms, ds] = await Promise.all([teamRef.collection("seats").get(g), teamRef.collection("members").get(g), teamRef.collection("config").doc("designations").get(g)]);
        D.seats = ss.docs.map((d) => Object.assign({ id: d.id }, d.data()));
        D.members = ms.docs.map((d) => Object.assign({ uid: d.id }, d.data())).filter((m) => m.status !== "contractor");
        if (ds.exists) D.desig = ds.data();
      } catch (e) { console.warn("sync skipped: server not reached", e); return; }
    }
    // 22 Dec (PHONE39) Once: "Give tasks to everyone" goes on for every designation and person; switching it off later stays off.
    if (RB.isOwner() && D.desig && !D.desig.giveAllOn) {
      const list = RB.desigList().map((d) => Object.assign({}, d, { app: Object.assign({}, d.app || {}, { giveAll: true }) }));
      try {
        await RB.Store.put("config", "designations", { list, giveAllOn: Date.now() }, true, true);
        D.desig = Object.assign({}, D.desig, { list, giveAllOn: Date.now() });
        for (const s of D.seats.filter((x) => x.override && x.override.app && x.override.app.giveAll === false)) {
          await RB.Store.put("seats", s.id, { override: { app: { giveAll: true } } }, true, true);
          s.override.app.giveAll = true;
        }
      } catch (e) { console.warn("giveAll switch-on skipped", e); }
    }
    const writes = [];
    D.seats.forEach((s) => {
      // Every seat keeps its permissions on itself, so whoever signs in (phone or web) gets them at once.
      if (s.role !== "owner" && s.gmail) {
        const e0 = RB.effective(s), p0 = { app: e0.app, portal: e0.portal, set: e0.set, lock: e0.lock };
        if (JSON.stringify(s.perms) !== JSON.stringify(p0)) writes.push(RB.Store.put("seats", s.id, { perms: p0 }, true, true).catch((err) => console.warn("sync seat", s.id, err)));
      }
      if (s.status !== "filled" || !s.uid) return;
      // Only an owner may write an owner's row; a Team editor skips it (the server would refuse the whole save otherwise).
      if (s.role === "owner" && !RB.isOwner()) return;
      const e = RB.effective(s), h0 = RB.headOf(s), head = h0 && h0.virtual ? RB.boardOwners().find((o) => o.uid) : h0;
      const chain = RB.chainOf(s).filter((h) => h.status === "filled" && h.uid).map((h) => h.uid);
      const data = {
        // The seat's name is the only name shown anywhere (locked 23 Nov), so the member row follows it.
        name: s.name || (RB.member(s.uid) || {}).name || "",
        seatId: s.id, designation: s.designation || "", dept: s.dept || "", reportsTo: head && head.uid ? head.uid : "", managers: chain,
        // 28 Nov (B3) ownerLock: the owner's own phone follows these like the team's ("Lock my phone like the team").
        perms: Object.assign({ app: e.app, portal: e.portal, set: e.set, lock: e.lock }, s.role === "owner" ? { ownerLock: s.ownerLock === true } : {}), setDossier: false, canGiveTo: RB.canGiveTo(s).filter((x) => x.uid && x.status === "filled").map((x) => x.uid),
        role: s.role === "owner" ? "owner" : "member",
        docDesigs: Array.from(new Set([s.designation].concat(RB.descendants(s.id).map((x) => x.designation)).filter(Boolean))),
        also: s.also || [],   // WEB21 other jobs this person covers (plot steps go to them too)
        phone: s.phone || "",   // the official phone: the phone app's Call list reads it from the member row, so it follows the seat whenever it changes
      };
      const cur = RB.member(s.uid);
      // N3 A time stamp on every change of his web settings; the phone writes back the stamp it holds (health.setAt).
      const same = cur && JSON.stringify(cur.perms) === JSON.stringify(data.perms);
      data.permsAt = same && cur.permsAt ? cur.permsAt : Date.now();
      if (cur && cur.permsAt && JSON.stringify([cur.name, cur.seatId, cur.designation, cur.dept, cur.reportsTo, cur.managers, cur.perms, cur.canGiveTo, cur.role, cur.docDesigs, cur.also || [], cur.phone || ""]) === JSON.stringify([data.name, data.seatId, data.designation, data.dept, data.reportsTo, data.managers, data.perms, data.canGiveTo, data.role, data.docDesigs, data.also, data.phone])) return;
      writes.push(RB.Store.put("members", s.uid, data, true, true).catch((err) => console.warn("sync", s.uid, err)));
    });
    await Promise.all(writes);
  };

  // ------------------------------------------------------------------ start
  const $app = () => document.getElementById("app");
  const BOOT = $app().innerHTML; // the loading animation from index.html, shown again while a join is checked
  /** The sign-in look (skyline + glass card) for every screen before the portal opens. */
  const lpage = (inner) => `<div class="center login"><div class="lcard"><img class="logo" src="logo.svg" alt="Rafiq Builders">${inner}</div><div class="lfoot">© Rafiq Builders &amp; Developers</div></div>`;
  const GLOGO = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="#4285F4" d="M23.5 12.3c0-.8-.1-1.6-.2-2.3H12v4.4h6.5a5.6 5.6 0 0 1-2.4 3.6v3h3.9c2.2-2.1 3.5-5.1 3.5-8.7z"/><path fill="#34A853" d="M12 24c3.2 0 6-1.1 7.9-2.9l-3.9-3c-1.1.7-2.4 1.2-4 1.2-3.1 0-5.7-2.1-6.7-4.9h-4v3.1A12 12 0 0 0 12 24z"/><path fill="#FBBC05" d="M5.3 14.4a7.2 7.2 0 0 1 0-4.7V6.6h-4a12 12 0 0 0 0 10.8z"/><path fill="#EA4335" d="M12 4.8c1.8 0 3.3.6 4.6 1.8l3.4-3.4A12 12 0 0 0 1.3 6.6l4 3.1C6.3 6.9 8.9 4.8 12 4.8z"/></svg>';
  RB.message = (a, b, out) => {
    $app().innerHTML = lpage(`<h2>${a}</h2><div class="muted">${b}</div>${out ? '<button class="btnt" id="so">Sign out</button>' : ""}`);
    const so = document.getElementById("so"); if (so) so.onclick = () => firebase.auth().signOut().then(() => location.reload());
  };
  function signInPage() {
    $app().innerHTML = lpage(`<h2>Rafiq Builders</h2><div class="muted">Sign in with your official Gmail</div>
      <button class="gbtn" id="gs">${GLOGO}Sign in with Google</button>`);
    document.getElementById("gs").onclick = () => firebase.auth().signInWithPopup(new firebase.auth.GoogleAuthProvider()).catch((e) => RB.alertBox(RB.esc(e.message)));
  }
  /** A signed-in Gmail with no place in the team yet (or an old join request). A Gmail that has a seat joins at once. */
  async function joinPage(u, knownTeam, wasPending) {
    $app().innerHTML = BOOT;
    const mail = (u.email || "").trim().toLowerCase();
    let t = knownTeam, seat = null;
    try {
      if (!t) {
        const q = await db.collection("codes").where("teamName", "==", "Rafiq Builders").limit(1).get();
        t = q.docs[0] && q.docs[0].data().teamId;
      }
      if (t) { const sd = await db.collection("teams").doc(t).collection("seats").doc(mail).get(); seat = sd.exists ? sd.data() : null; }
    } catch (e) { seat = null; }
    const join = async () => {
      if (!t) throw new Error("Couldn't find the Rafiq Builders team.");
      const now = Date.now();
      const base = { name: u.displayName || "", email: u.email || "", phone: "", role: "member", reportsTo: "", managers: [], joinedAt: now, lastSeen: now };
      const mref = db.collection("teams").doc(t).collection("members").doc(u.uid);
      await mref.set(seat ? Object.assign(base, { status: "active", seatId: mail }, seat.perms && !wasPending ? { perms: seat.perms } : {}) : Object.assign(base, { status: "pending" }));
      await db.collection("users").doc(u.uid).set({ teamId: t });
      location.reload();
    };
    if (seat) {
      try { return await join(); } catch (e) { console.warn("auto join", e); }
    }
    // No seat for this Gmail: nothing to fill in or request (locked 23 Nov). The manager adds the Gmail in Team › People.
    $app().innerHTML = lpage(`<h2>Your Gmail isn't added yet</h2>
      <div class="muted">Signed in as ${RB.esc(u.email)}.<br>Ask your manager to add it, then tap Try again.</div>
      <button class="btnp" id="jn">Try again</button><button class="btnt" id="so">Sign out</button>`);
    document.getElementById("so").onclick = () => firebase.auth().signOut().then(() => location.reload());
    document.getElementById("jn").onclick = () => location.reload();
  }
  RB.alertBox = (t) => { const m = document.getElementById("modal"); m.innerHTML = `<div class="back"><div class="dlg"><div>${t}</div><div style="text-align:right;margin-top:12px"><button class="btnp" id="ok">OK</button></div></div></div>`; document.getElementById("ok").onclick = () => (m.innerHTML = ""); };

  RB.start = function () {
    if (RB.DEMO) {
      const asM = (location.search.match(/[?&]as=([\w-]+)/) || [])[1];
      Object.assign(D, window.DEMO_DATA.make());
      uid = asM || D.team.ownerUid; D.me = RB.member(uid);
      RB.ready(); return;
    }
    firebase.initializeApp(window.FIREBASE_CONFIG);
    db = firebase.firestore();
    // WEB10 Keep a copy of the team's data in this browser: the portal opens at once from it and refreshes from the server after.
    db.enablePersistence({ synchronizeTabs: true }).catch((e) => console.warn("cache", e && e.code));
    firebase.auth().onAuthStateChanged(async (u) => {
      if (!u) return signInPage();
      uid = u.uid;
      try {
        // The team of this browser is remembered, so the three reads go out together instead of one after another.
        let t0 = ""; try { t0 = localStorage.getItem("rb_team_" + uid) || ""; } catch (e) { t0 = ""; }
        // This browser's copy first (instant); the server only when there is no copy yet. The live listeners refresh it all after.
        const fast = (ref) => ref.get({ source: "cache" }).then((x) => (x.exists ? x : ref.get()), () => ref.get());
        const usP = fast(db.collection("users").doc(uid));
        const read = (t) => Promise.all([fast(db.collection("teams").doc(t)), fast(db.collection("teams").doc(t).collection("members").doc(uid))]);
        let pre = t0 ? read(t0) : null; if (pre) pre.catch(() => {});
        const us = await usP;
        const t = us.exists && us.data().teamId;
        if (us.exists) RB.theme.pull(us.data().portalTheme);
        if (!t) return joinPage(u);
        try { localStorage.setItem("rb_team_" + uid, t); } catch (e) { /* remembering is optional */ }
        teamRef = db.collection("teams").doc(t);
        const [ts, ms] = await (pre && t === t0 ? pre.catch(() => read(t)) : read(t));
        D.team = Object.assign({ id: t }, ts.data());
        D.me = ms.exists ? Object.assign({ uid }, ms.data()) : null;
        if (!D.me) return joinPage(u, t);
        // Signed in on the phone first: the member row has no portal access yet. Copy it from the seat of this Gmail.
        const mail = (u.email || "").trim().toLowerCase();
        if (D.me.status === "active" && D.me.role !== "owner" && D.me.seatId === mail) {
          try {
            const sp = (await teamRef.collection("seats").doc(mail).get({ source: "server" })).data();   // 7 Dec never the saved copy
            if (sp && sp.perms && JSON.stringify(sp.perms) !== JSON.stringify(D.me.perms || null)) {
              await teamRef.collection("members").doc(uid).update({ perms: sp.perms });
              D.me.perms = sp.perms;
            }
          } catch (e) { console.warn("self perms", e); }
        }
        if (D.me.status === "pending") return joinPage(u, t, true);
        if (!RB.isOwner() && !(D.me && D.me.status === "active" && D.me.perms && D.me.perms.portal && RB.SECTIONS.some(([k]) => D.me.perms.portal[k] && D.me.perms.portal[k] !== "none"))) {
          return RB.message("You don't have access to the portal.", "Ask an owner. The phone app still works. Signed in as " + RB.esc(u.email) + ".", true);
        }
        listen(); RB.ready();
        // An owner or Team editor opening the portal also keeps every seat's permissions up to date.
        if (RB.isOwner() || RB.canEdit("team")) setTimeout(() => RB.sync().catch(() => {}), 4000);
      } catch (e) { RB.message("Couldn't open the portal.", RB.esc(e.message || e) + "<br>If this is the first time, the new Firestore rules may not be pasted yet.", true); }
    });
  };

  let softT = null;
  // Point 4 (30 Nov): cloud updates wait while you type (until you leave the field or stop typing for 2 s), and while a
  // drop-down or date/time picker is in use (until you leave it), so the page never redraws under your hands.
  let typedAt = 0;
  document.addEventListener("input", () => (typedAt = Date.now()), true);
  document.addEventListener("keydown", () => (typedAt = Date.now()), true);
  const busy = () => {
    const a = document.activeElement, app = document.getElementById("app");
    if (!a || !app || !app.contains(a)) return false;
    if (a.tagName === "SELECT" || /^(date|time|datetime-local|month|week)$/.test(a.type)) return true;
    return (a.tagName === "TEXTAREA" || (a.tagName === "INPUT" && !/^(checkbox|radio|button|submit|range|color|file)$/.test(a.type))) && Date.now() - typedAt < 2000;
  };
  RB.soft = () => {
    if (RB.hold || document.getElementById("modal").innerHTML) return;
    clearTimeout(softT);
    softT = setTimeout(function go() { if (busy()) softT = setTimeout(go, 500); else if (RB.render) RB.render(); }, 250);
  };
  /** WEB10 The lists still waiting for their first data: the page says "Loading…" instead of "No … yet" until they arrive. */
  RB.waiting = new Set();
  const once = (k) => { RB.waiting.add(k); return () => { if (RB.waiting.delete(k)) RB.soft(); }; };
  RB.loading = () => !RB.DEMO && RB.waiting.size > 0;
  function listen() {
    setTimeout(() => { if (RB.waiting.size) { RB.waiting.clear(); RB.soft(); } }, 20000); // never wait for ever
    const onErr = () => {};
    const on = (q, k, fn) => { const d = once(k); q.onSnapshot((s) => { d(); fn(s); RB.soft(); }, () => d()); };
    const snap = (name, fn) => on(teamRef.collection(name), name, fn);
    const dMem = once("members");
    teamRef.collection("members").onSnapshot((s) => {
      dMem();
      // 27 Dec A contractor signed in on the phone has a member row too, but he is not staff: he shows in no list of people.
      const everyone = s.docs.map((d) => Object.assign({ uid: d.id }, d.data()));
      D.members = everyone.filter((m) => m.status !== "contractor"); D.conMembers = everyone.filter((m) => m.status === "contractor");
      D.me = RB.member(uid) || D.me;
      // WEB9 keep my Google photo on my member row for the avatars (its own write, so older rules only skip it).
      const ph = (firebase.auth().currentUser || {}).photoURL || "";
      if (ph && D.me && D.me.photo !== ph && !RB.photoSent) { RB.photoSent = true; teamRef.collection("members").doc(uid).update({ photo: ph }).catch(() => {}); }
      D.members.forEach((m) => {
        if (D.own[m.uid] !== undefined || m.status !== "active") return;
        D.own[m.uid] = [];
        teamRef.collection("own").doc(m.uid).collection("tasks").onSnapshot((q) => { D.own[m.uid] = q.docs.map((d) => Object.assign({ id: d.id }, d.data())); RB.soft(); }, onErr);
        if (!(RB.isOwner() || RB.canEdit("docs")) && (m.uid === uid || (m.managers || []).includes(uid))) teamRef.collection("reading").doc(m.uid).onSnapshot((q) => { if (q.exists) D.reading[m.uid] = q.data(); RB.soft(); }, onErr);
        teamRef.collection("days").doc(m.uid).onSnapshot((q) => { if (q.exists) D.days[m.uid] = q.data(); RB.soft(); }, onErr);
        teamRef.collection("dossier").doc(m.uid).onSnapshot((q) => { if (q.exists) { D.dossier[m.uid] = q.data(); RB.dosLegacy && RB.dosLegacy(m.uid); } RB.soft(); }, onErr);
      });
      RB.soft();
    }, (e) => { dMem(); RB.message("Couldn't read the team.", RB.esc(e.message), true); });
    snap("seats", (s) => (D.seats = s.docs.map((d) => Object.assign({ id: d.id }, d.data()))));
    let plain = [], pols = [];
    const merge = () => (D.docs = plain.concat(pols));
    snap("docs", (s) => { plain = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); merge(); });
    const seeAllPol = RB.isOwner() || RB.canEdit("docs");
    const myDes = () => ((D.me && D.me.designation) || (RB.seatOfUid(uid) || {}).designation || "");
    const polMap = {}, watched = new Set();
    const setPols = () => { pols = Object.values(polMap); merge(); RB.soft(); };
    if (seeAllPol) on(teamRef.collection("policies"), "policies", (s) => { s.docs.forEach((d) => (polMap[d.id] = Object.assign({ id: d.id, type: "policy" }, d.data()))); Object.keys(polMap).forEach((k) => { if (!s.docs.some((d) => d.id === k)) delete polMap[k]; }); setPols(); }, onErr);
    RB.watchPolicies = (byDesig) => {
      if (seeAllPol) return;
      ((byDesig || {})[myDes()] || []).forEach((pid) => { if (watched.has(pid)) return; watched.add(pid); teamRef.collection("policies").doc(pid).onSnapshot((q) => { if (q.exists) polMap[pid] = Object.assign({ id: pid, type: "policy" }, q.data()); else delete polMap[pid]; setPols(); }, () => {}); });
    };
    if (seeAllPol) snap("reading", (s) => s.docs.forEach((d) => (D.reading[d.id] = d.data())));
    on(teamRef.collection("changelog").orderBy("at", "desc").limit(200), "changelog", (s) => { D.changelog = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); RB.soft(); }, onErr);
    // v0.59.1 Team Performance for everyone (rules seesAll): the whole list, view only.
    const allTp = RB.level("app") !== "none" && ((D.me && D.me.perms && D.me.perms.portal) || {}).appScope === "all";
    const tq = RB.isOwner() || allTp ? teamRef.collection("tasks") : teamRef.collection("tasks").where("viewers", "array-contains", uid);
    on(tq, "tasks", (s) => { const l = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); if (RB.isOwner()) D.matTasks = l.filter((t) => t.mat); D.tasks = l.filter((t) => !t.test); RB.soft(); }, onErr);
    on(teamRef.collection("config"), "config", (s) => { D.plotSop = null; D.plotSopX = null; D.holidays = null; s.docs.forEach((d) => { if (d.id === "holimport") D.holimport = d.data(); if (d.id === "holidays") D.holidays = d.data(); if (d.id === "reasons") D.reasons = d.data(); if (d.id === "meeting") D.cfg = d.data(); if (d.id === "designations") D.desig = d.data(); if (d.id === "policyIndex") RB.watchPolicies(d.data().byDesig); if (d.id === "plotsop") D.plotSop = d.data(); if (d.id === "plotsopx") D.plotSopX = d.data(); if (d.id === "waSent") D.waSent = d.data(); if (d.id === "home") D.home = d.data(); if (d.id === "store") D.store = d.data(); if (d.id === "storeFlow") D.storeFlow = d.data(); if (d.id === "top3") D.top3 = d.data(); }); RB.soft(); }, onErr);
    // 6 Dec Announcements (📢): the people who post them read all, with their quiet "seen" marks.
    if (RB.isOwner() || RB.level("announce") === "edit") on(teamRef.collection("announce").orderBy("at", "desc").limit(300), "announce", (s) => { D.ann = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); RB.soft(); }, onErr);
    // Plot files: the files themselves.
    if (RB.level("plot") !== "none") snap("plotfiles", (s) => (D.plot = s.docs.map((d) => Object.assign({ id: d.id }, d.data()))));
    // Plot files: the step tasks of every file (the rules let Plot files access read tasks marked plot: true).
    if (RB.level("plot") !== "none") on(teamRef.collection("tasks").where("plot", "==", true), "plotTasks", (s) => { D.plotTasks = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); RB.soft(); }, onErr);
    // Material (27 Dec): every demand and its step tasks. Test demands are the owner's alone; the contractors list and who waits to sign in.
    const all = (s) => s.docs.map((d) => Object.assign({ id: d.id }, d.data()));
    if (RB.isOwner()) { snap("demands", (s) => (D.demands = all(s))); snap("vendors", (s) => (D.vendors = all(s))); }
    else if (RB.level("material") !== "none") {
      on(teamRef.collection("demands").where("test", "==", false), "demands", (s) => (D.demands = all(s)));
      on(teamRef.collection("tasks").where("mat", "==", true).where("test", "==", false), "matTasks", (s) => (D.matTasks = all(s)));
    }
    if (RB.canEdit("contractors")) { snap("contractors", (s) => (D.contractors = all(s))); on(teamRef.collection("conIn").where("res", "==", "wait"), "conIn", (s) => (D.conIn = all(s))); }
    if (RB.isOwner()) snap("plotsopv", (s) => (D.plotSopV = s.docs.map((d) => Object.assign({ id: d.id }, d.data()))));
    // 29 Nov Points for the next meeting (staff note them on the phone; the meeting handles them). Meeting runners read all.
    if (RB.level("meetings") === "edit" || RB.isOwner()) on(teamRef.collection("points"), "points", (s) => { D.points = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); RB.soft(); }, onErr);
    if (RB.level("meetings") !== "none") on(teamRef.collection("meetings").orderBy("startedAt", "desc").limit(100), "meetings", (s) => { D.meetings = s.docs.map((d) => Object.assign({ id: d.id }, d.data())); RB.soft(); }, onErr);
  }
})();
