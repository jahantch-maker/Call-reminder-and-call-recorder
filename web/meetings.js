/* Meetings (redesign locked 29 Nov 2026, pending-list M1-M29, mockups/meetings-redesign/v2):
 *  · Left menu: Start meeting · Past meetings · Meeting tasks (pending, from all meetings).
 *  · A running meeting fills the page (only the main left menu stays): 6 steps (Attendance · Last tasks · Team Performance ·
 *    Today's points · Read-back · Minutes and close) and one bottom bar (+ Task · + Note · + Point · Today ▾ · Back / Next).
 *  · After Close the minutes stay open for changes for a few minutes (Settings › Meetings), then lock for good.
 *  · Points for the next meeting (points/{id}): noted on the phone, raised in a meeting, parked to the next one.
 * Views return HTML; the shell (shell.js) draws them and calls RB.meet.bind(root). Task rows and Timelines come from tp.js.
 */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, Store = RB.Store, S = RB.S, C = RB.calc, DEMO = RB.DEMO;
  const { esc, first, fmtDay, fmtWhen, fmtShort, member } = RB;
  const { STEP_NAMES, reasonsCfg, red, stepsFor, team, items, startOfDay } = C;
  const DAY = 86400000;
  const $modal = document.getElementById("modal");
  let $app = document.getElementById("content");
  Object.assign(S, { view: "home", settingsTab: "reasons", minutesId: null, mq: "", mtype: "all", mtSort: "new", mtWho: "", mtpTab: "people", mToday: false }, S);
  let RUN = null; // running meeting: {id, type, steps: [{key, min}], i, stepStart}
  const render = () => RB.render();

  // ------------------------------------------------------------------ small helpers
  const dayL = (t) => new Date(t).toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short" });
  const clk = (t) => new Date(t).toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" });
  const plural = (n, w) => n + " " + w + (n === 1 ? "" : "s");
  const isDone = (t) => t.status === "done" || t.status === "checked";
  const live = (t) => t && t.status !== "cancelled" && t.status !== "returned";
  const typeName = (m) => (m.type === "weekly" ? "Weekly" : "Daily") + " meeting";
  const mtgTasks = (m) => (m.actions || []).map((id) => D.tasks.find((t) => t.id === id)).filter(live);
  const meetingOf = (id) => D.meetings.find((m) => (m.actions || []).includes(id));
  const openTasks = () => D.tasks.filter((t) => t.meeting && live(t) && !isDone(t));
  const lastMeeting = (before) => D.meetings.find((m) => m.closedAt && (!before || m.startedAt < before));
  const openMin = () => { const v = D.cfg && D.cfg.openMin, n = Number(v); return v != null && v !== "" && Number.isFinite(n) && n >= 0 ? n : 30; };
  /** M7 Open for changes: closed less than N minutes ago and not locked by hand. */
  const isOpen = (m) => !!m.closedAt && !m.lockedAt && Date.now() < m.closedAt + openMin() * 60000;
  const canEdit = () => RB.isOwner() || RB.level("meetings") === "edit";
  const curMeeting = () => RUN && D.meetings.find((m) => m.id === RUN.id);
  /** The people of this meeting: the ones in its attendance (old meetings had the whole team). */
  const attPeople = (m) => team().filter((p) => (m.attendance || {})[p.uid] != null);
  const stepNo = (key) => (RUN ? RUN.steps.findIndex((s) => s.key === key) + 1 : 0);
  const av = (uid) => { const m = member(uid) || {}; return `<span class="tp-av">${m.photo ? `<img src="${esc(m.photo)}" alt="" referrerpolicy="no-referrer">` : esc((first(m.name)[0] || "?").toUpperCase())}</span>`; };
  const ghead = (t, p) => `<div class="ghead"><h2>${t}</h2>${p ? `<p>${p}</p>` : ""}</div>`;
  const none = '<div class="mt-none">None</div>';
  /** Late first (oldest date first), then the rest by date. */
  const lateFirst = (list) => { const now = Date.now(), o = (t) => (!isDone(t) && t.due && t.due < now ? 0 : 1); return list.slice().sort((a, b) => o(a) - o(b) || (a.due || 9e15) - (b.due || 9e15)); };
  const MEET_LBL = '<span class="tp-lbl mtl">🤝 Meeting</span>';
  const mtgChip = (m) => (m ? `<span class="mt-mtg">📅 ${dayL(m.startedAt)} · ${typeName(m)}</span>` : "");
  /** A meeting task as the Team Performance › Person row (M4/M5): tick when done, red when late, else its date. */
  const row = (t, now, o) => RB.tpv.row(RB.tpv.itemOf(t), first(t.toName), now, Object.assign({ label: MEET_LBL + ((o && o.mtg) ? mtgChip(o.mtg) : "") }, (o && o.x) || {}));

  // ------------------------------------------------------------------ meeting times and people (29 Nov N3-N8)
  const MT_DEF = { daily: { days: [6, 0, 1, 2, 3, 4], at: 660 }, weekly: { day: 6, at: 660 } };   // until set: daily Sat-Thu, weekly Saturday, 11 AM
  const mtTimes = (type) => Object.assign({}, MT_DEF[type], ((D.cfg && D.cfg.times) || {})[type] || {});
  const joinIds = (type) => ((D.cfg && D.cfg.joins) || {})[type] || [];
  /** Who joins this meeting (Settings › Meetings). While nobody is ticked, the whole team. */
  const joiners = (type) => { const all = team(), j = all.filter((p) => joinIds(type).includes(p.uid)); return j.length ? j : all; };
  const tpOnlyOn = () => !(D.cfg && D.cfg.tpOnlyMeeting === false);
  /** The next meeting of this type after today: a meeting day that is not a holiday, at its start time. */
  function nextMeetingAt(type, now) {
    const c = mtTimes(type), days = type === "weekly" ? [Number(c.day)] : (c.days || []).map(Number), hol = new Set(((D.holidays && D.holidays.dates) || []).map((h) => h.d));
    for (let i = 1; i <= 90; i++) { const d = RB.tp.addDays(startOfDay(now), i); if (days.includes(new Date(d).getDay()) && !hol.has(RB.tp.isoDay(d))) return d + Number(c.at) * 60000; }
    return null;
  }
  const hm = (min) => clk(startOfDay(Date.now()) + min * 60000);

  // ------------------------------------------------------------------ attendance
  const ATT = { present: "Present", notyet: "Not here yet", late: "Came late", leave: "Leave", absent: "Absent" };
  const attOf = (m, uid) => (m.attendance || {})[uid] || "present";
  const namesWith = (m, k) => Object.keys(m.attendance || {}).filter((u) => m.attendance[u] === k).map((u) => first((member(u) || {}).name)).filter(Boolean);
  /** "Present 6 · Late: Bilal · Absent: Kamran · Leave: Zubair" (M4: names, not only counts). */
  function attText(m, html) {
    const b = (t) => (html ? `<b>${t}</b>` : t), n = namesWith(m, "present").length;   // late ones are named after it
    return ["Present " + n].concat([["late", "Late"], ["absent", "Absent"], ["leave", "Leave"], ["notyet", "Not here yet"]].filter(([k]) => namesWith(m, k).length).map(([k, l]) => b(l + ":") + " " + esc(namesWith(m, k).join(", ")))).join(" · ");
  }
  /** One tinted row per person with one-tap buttons (M21/M22); the same row in step 1 and in Minutes and close. */
  function attRow(m, uid, opts) {
    const v = attOf(m, uid), on = (k) => (k === "present" ? v === "present" || v === "late" : k === "notyet" ? v !== "present" && v !== "late" : v === k);
    const cls = { present: "p", notyet: "n", late: "late", leave: "l", absent: "abs" };
    return `<div class="mt-pr">${av(uid)}<span class="nm">${esc(first((member(uid) || {}).name))}</span><span class="mt-seg">${opts.map((k) => `<button class="${opts.length === 2 && on(k) || opts.length === 3 && v === k ? "on " + cls[k] : ""}" data-att="${uid}:${k}" aria-pressed="${opts.length === 2 ? on(k) : v === k}">${ATT[k]}</button>`).join("")}</span></div>`;
  }

  // ------------------------------------------------------------------ minutes text (WhatsApp)
  function minutesText(m) {
    const L = ["Meeting " + fmtShort(m.startedAt), attText(m, false)];
    if ((m.decisions || []).length) { L.push("Decided:"); m.decisions.forEach((d) => L.push("- " + d.text)); }   // old meetings only (M17)
    const ts = mtgTasks(m);
    if (ts.length) { L.push("Tasks:"); ts.forEach((t) => L.push("- " + first(t.toName) + ": " + t.title + (t.due ? ", by " + fmtDay(t.due) : ""))); }
    (m.notes || []).forEach((n) => L.push("Note: " + n.text));
    return L.join("\n");
  }
  function waCard(m, extra) {
    const changed = m.sharedAt && m.changedAt && m.changedAt > m.sharedAt;
    return `<div class="wa mt-wa"><div class="mt-wat">Preview · WhatsApp</div><div class="wab" data-keep="wa">${esc(minutesText(m))}</div>${changed ? '<div class="note" style="margin-top:10px">⚠ Changed after sharing</div>' : ""}
      ${canEdit() ? `<button class="btnw" style="margin-top:10px;width:100%" data-share="${m.id}">${changed ? "Share again on WhatsApp" : "Share on WhatsApp"}</button>` : ""}${m.sharedAt ? `<div class="foot">Shared ${fmtWhen(m.sharedAt)}</div>` : ""}${extra || ""}</div>`;
  }

  // ------------------------------------------------------------------ Start meeting
  function vHome() {
    const now = Date.now(), last = lastMeeting(), open = openTasks().length, pts = D.points.filter((p) => p.status === "open").length;
    const tot = (t) => stepsFor(t).filter((s) => s[2]).reduce((p, s) => p + Number(s[1]), 0);
    return ghead("Start meeting", "Pick the meeting. It opens full screen, one step at a time.") + `<div class="center mt-home"><div class="muted">${fmtWhen(now)}</div>
      <button class="bigbtn btnp" data-start="daily">▶ Start daily meeting · ${tot("daily")} min</button>
      <button class="bigbtn btnp" data-start="weekly">▶ Start weekly meeting · ${tot("weekly")} min</button>
      ${RB.canEdit("meetings") ? '<button class="bigbtn btnt" data-multifu="From Meetings">+ Follow-up task for many people</button>' : ""}
      <div class="muted" style="font-size:12.5px">${last ? "Last meeting: " + dayL(last.startedAt) + " · " + last.type + " · " : ""}${plural(open, "meeting task")} pending · ${plural(pts, "point")} noted for the next meeting</div>
      ${DEMO ? '<div class="note">Sample data: this is a preview, nothing is saved.</div>' : ""}</div>`;
  }

  // ------------------------------------------------------------------ Past meetings (M4-M7, M29)
  function vMinutes() {
    const list = D.meetings.filter((x) => S.mtype === "all" || x.type === S.mtype), q = (S.mq || "").toLowerCase();
    const shown = q ? list.filter((x) => minutesText(x).toLowerCase().includes(q)) : list;
    const m = shown.find((x) => x.id === S.minutesId) || shown[0];
    const chips = [["all", "All"], ["daily", "Daily"], ["weekly", "Weekly"]].map(([k, l]) => `<button class="tp-chip ${S.mtype === k ? "on" : ""}" data-mtype="${k}">${l}</button>`).join("");
    const left = `<div class="mt-card mt-list"><div class="tp-chips">${chips}</div><input id="mq" placeholder="🔍 Search minutes" value="${esc(S.mq || "")}" aria-label="Search minutes">
      <div class="mt-lscroll" data-keep="mlist">${shown.map((x) => `<button class="mt-mrow ${m && x.id === m.id ? "on" : ""}" data-minutes="${x.id}">${dayL(x.startedAt)} · ${x.type}${RUN && RUN.id === x.id ? '<span class="t live">Running</span>' : !x.closedAt ? '<span class="t">Not closed</span>' : ""}</button>`).join("") || '<div class="mt-none">No meetings yet.</div>'}</div></div>`;
    if (!m) return ghead("Past meetings", "") + `<div class="body mt-past">${left}</div>`;
    S.minutesId = m.id;
    const now = Date.now(), open = canEdit() && isOpen(m), ts = lateFirst(mtgTasks(m));
    let bar = "";
    if (!m.closedAt && canEdit() && !(RUN && RUN.id === m.id)) bar = `<div class="mt-bar">This meeting was never closed (the browser was shut).<span class="sp"></span><button class="btnp" data-continue="${m.id}">Continue meeting</button></div>`;
    else if (open) bar = `<div class="mt-bar">⏳ Open for changes · <span id="mlock">locks in ${Math.max(1, Math.ceil((m.closedAt + openMin() * 60000 - now) / 60000))} min</span><span class="sp"></span><button class="btnt" data-lock="${m.id}">Lock now</button></div>`;
    const dec = (m.decisions || []).length ? `<div class="mt-mh">DECISIONS</div>${m.decisions.map((d) => `<div class="mt-line">${esc(d.text)}</div>`).join("")}` : "";
    const mid = `<div class="mt-mid">${bar}<div class="mt-card"><div class="mt-mh">ATTENDANCE</div><div class="mt-att">${attText(m, true)}</div></div>
      <div class="mt-card">${dec}<div class="mt-mh">NOTES</div>${(m.notes || []).map((n) => `<div class="mt-line">${esc(n.text)}</div>`).join("") || none}
        ${open ? '<div class="mt-add"><input id="addNote" placeholder="+ Add a note" aria-label="Add a note"><button class="btnt" data-addnote="1">Add</button></div>' : ""}</div>
      <div class="mt-card"><div class="mt-mh">TASKS</div>${ts.map((t) => row(t, now)).join("") || none}${open ? '<div class="mt-add"><button class="btnt" data-newtask="1">+ Task</button></div>' : ""}
        ${m.closedAt && !open ? '<div class="foot" style="margin-top:10px">Closed and locked · nothing can be added.</div>' : ""}</div></div>`;
    const sub = dayL(m.startedAt) + " · " + typeName(m).toLowerCase() + (open ? " · closed " + (now - m.closedAt < 60000 ? "just now" : Math.round((now - m.closedAt) / 60000) + " min ago") : "");
    return ghead("Past meetings", sub) + `<div class="body mt-past">${left}${mid}${waCard(m)}</div>`;
  }

  // ------------------------------------------------------------------ Meeting tasks (M9, M10, M20)
  function vActions() {
    const now = Date.now(), all = openTasks();
    const ppl = {}; all.forEach((t) => (ppl[t.toUid] = (ppl[t.toUid] || 0) + 1));
    if (S.mtWho && !ppl[S.mtWho]) S.mtWho = "";
    const mine = all.filter((t) => !S.mtWho || t.toUid === S.mtWho);
    const ms = D.meetings.slice().sort((a, b) => (b.startedAt - a.startedAt) * (S.mtSort === "old" ? -1 : 1));
    const seen = new Set(), groups = [];
    ms.forEach((m) => { const ts = mine.filter((t) => (m.actions || []).includes(t.id) && !seen.has(t.id)); ts.forEach((t) => seen.add(t.id)); if (ts.length) groups.push([dayL(m.startedAt).toUpperCase() + " · " + typeName(m).toUpperCase(), ts]); });
    const rest = mine.filter((t) => !seen.has(t.id)); if (rest.length) groups.push(["OTHER MEETING TASKS", rest]);
    const chips = `<div class="tp-chips"><span class="mt-lb">SORT</span><button class="tp-chip ${S.mtSort !== "old" ? "on" : ""}" data-mtsort="new">Newest first</button><button class="tp-chip ${S.mtSort === "old" ? "on" : ""}" data-mtsort="old">Oldest first</button><span class="mt-sep"></span>
      <span class="mt-lb">PERSON</span><button class="tp-chip ${!S.mtWho ? "on" : ""}" data-mtwho="">All <b>${all.length}</b></button>${Object.entries(ppl).sort((a, b) => b[1] - a[1] || first((member(a[0]) || {}).name).localeCompare(first((member(b[0]) || {}).name))).map(([u, n]) => `<button class="tp-chip ${S.mtWho === u ? "on" : ""}" data-mtwho="${esc(u)}">${esc(first((member(u) || {}).name || "?"))} <b>${n}</b></button>`).join("")}</div>`;
    const body = groups.map(([h, ts]) => `<div class="mt-gh">${h}<span>· ${ts.length} pending</span></div>${lateFirst(ts).map((t) => row(t, now)).join("")}`).join("") || '<div class="mt-none">No meeting tasks pending. 👍</div>';
    return ghead("Meeting tasks", "Pending tasks from all meetings. Late first in each meeting. Done ones move to Past meetings.") + `<div class="body" style="flex-direction:column"><div class="mt-card">${chips}${body}</div></div>`;
  }

  // ------------------------------------------------------------------ the running meeting
  async function startMeeting(type) {
    const steps = stepsFor(type).filter((s) => s[2]);
    const att = {}; joiners(type).forEach((p) => (att[p.uid] = "present"));
    const m = { type, startedAt: Date.now(), closedAt: 0, plannedMin: steps.reduce((p, s) => p + Number(s[1]), 0), attendance: att, notes: [], actions: [], agreed: {}, taskStep: {}, step: 0, sharedAt: 0 };
    const id = await Store.saveMeeting(m);
    if (!D.meetings.find((x) => x.id === id)) D.meetings.unshift(Object.assign({ id }, m));
    run(D.meetings.find((x) => x.id === id), 0);
  }
  function run(m, i) {
    const steps = stepsFor(m.type).filter((s) => s[2]).map((s) => ({ key: s[0], min: Number(s[1]) }));
    RUN = { id: m.id, type: m.type, steps, i: Math.max(0, Math.min(steps.length - 1, i || 0)), stepStart: Date.now() };
    S.mToday = false; S.mtpTab = "people"; S.tpSel = null; top(); render();
  }
  const top = () => { const c = document.getElementById("content"), p = document.querySelector(".pmain"); if (c) c.scrollTop = 0; if (p) p.scrollTop = 0; };
  async function saveCur(fn) { const m = curMeeting(); if (!m) return; fn(m); await Store.saveMeeting(m); render(); }
  const mmss = (ms) => { const s = Math.max(0, Math.floor(ms / 1000)); return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0"); };
  /** The step clock: this step's time against its minutes; on the last step the whole meeting against its plan. */
  function clockNow() {
    const m = curMeeting(), st = RUN.steps[RUN.i], last = RUN.i === RUN.steps.length - 1;
    const shown = last && m ? Date.now() - m.startedAt : Date.now() - RUN.stepStart, lim = last && m ? m.plannedMin * 60000 : st.min * 60000;
    return { txt: "⏱ " + mmss(shown) + " / " + mmss(lim), over: shown > lim };
  }
  function stepBar() {
    const n = RUN.steps.length, i = RUN.i, c = clockNow();
    return `<div class="stepbar"><b style="color:var(--on)">${RUN.type === "daily" ? "Daily" : "Weekly"} · step ${i + 1} of ${n} · ${STEP_NAMES[RUN.steps[i].key]}</b><div class="dots">${RUN.steps.map((_, k) => `<i class="${k < i ? "d" : k === i ? "c" : ""}"></i>`).join("")}</div><span class="clk ${c.over ? "over" : ""}" id="clk">${c.txt}</span></div>`;
  }
  // ---- points
  const pointsToday = (m) => D.points.filter((p) => p.status === "open" && p.parkedIn !== m.id);
  const raisedToday = (m) => D.points.filter((p) => p.src === "meeting" && p.mtg === m.id);
  /** M18 Today so far: everything recorded in this meeting, sliding up from the bottom bar, in place. */
  function todayPanel(m) {
    const ts = mtgTasks(m), ns = m.notes || [], ps = raisedToday(m), sn = (k) => (k ? "step " + k : "");
    const pStep = stepNo("points"), sm = (x) => `<small>${x}</small>`;
    const pState = (p) => (p.status === "task" ? "made a task" : p.status === "note" ? "added to notes" : p.parkedIn === m.id ? "moved to the next meeting" : pStep ? "waits in step " + pStep + ", " + STEP_NAMES.points : "moves to the next meeting");
    return `<div class="mt-today ${S.mToday ? "on" : ""}" id="mtoday" aria-hidden="${!S.mToday}"><div class="mt-th"><b>Today so far</b><span class="muted">everything recorded in this meeting</span><span class="sp"></span><button class="link" data-today="1">Close ▾</button></div>
      <div class="mt-3" data-keep="today"><div><div class="mt-mh">TASKS · ${ts.length}</div>${ts.map((t) => `<div class="mt-line">${esc(t.title)}${sm(esc(first(t.toName)) + (t.due ? " · due " + dayL(t.due) : "") + ((m.taskStep || {})[t.id] ? " · " + sn(m.taskStep[t.id]) : ""))}</div>`).join("") || none}</div>
      <div><div class="mt-mh">NOTES · ${ns.length}</div>${ns.map((n) => `<div class="mt-line">${esc(n.text)}${n.step ? sm(sn(n.step)) : ""}</div>`).join("") || none}</div>
      <div><div class="mt-mh">POINTS · ${ps.length}</div>${ps.map((p) => `<div class="mt-line pt">${esc(p.text)}${sm(pState(p))}</div>`).join("") || none}</div></div></div>`;
  }
  function pinBar(m) {
    const last = RUN.i === RUN.steps.length - 1, nT = mtgTasks(m).length, nN = (m.notes || []).length, nP = raisedToday(m).length;
    const left = last ? pointsToday(m).length : 0;
    return `<div class="mt-pinw">${left ? `<div class="mt-bar mt-left">⚠ ${plural(left, "point")} not handled · ${left === 1 ? "it moves" : "they move"} to the next meeting</div>` : ""}${todayPanel(m)}
      <div class="pin"><button class="btnt" data-newtask="1">+ Task</button><button class="btnt" data-multifu="From the meeting">+ Task for many</button><button class="btnt" data-quick="notes">+ Note</button><button class="btnt" data-newpoint="1">+ Point</button>
      <div class="sp mt-mid2"><button class="mt-tbtn ${S.mToday ? "on" : ""}" data-today="1" aria-expanded="${S.mToday}">Today: ${plural(nT, "task")} · ${plural(nN, "note")} · ${plural(nP, "point")} <span>${S.mToday ? "▴" : "▾"}</span></button></div>
      ${RUN.i > 0 ? '<button class="pill" data-step="-1">‹ Back</button>' : ""}${!last ? '<button class="btnp" data-step="1">Next ›</button>' : ""}</div></div>`;
  }
  const H = (t, s, right) => `<div class="subhead"><div><h3>${t}</h3><div class="s">${s || ""}</div></div>${right ? '<div class="sp"></div>' + right : ""}</div>`;
  function vRun() {
    const m = curMeeting(); if (!m) { RUN = null; return vHome(); }
    const key = RUN.steps[RUN.i].key, now = Date.now();
    let inner = "";
    if (key === "attendance") {
      const ps = attPeople(m), here = ps.filter((p) => ["present", "late"].includes(attOf(m, p.uid))).length;
      inner = H("Who is here?", "Tap one button for each person. Not here yet is settled at the end: came late, leave or absent.", `<span class="mt-cnt2">Present ${here} · Not here yet ${ps.length - here}</span>`)
        + `<div class="body"><div class="mt-card" style="width:100%"><div class="mt-2col">${ps.map((p) => attRow(m, p.uid, ["present", "notyet"])).join("") || '<div class="mt-none">No active team members yet.</div>'}</div></div></div>`;
    } else if (key === "lastTasks") {
      const last = lastMeeting(m.startedAt), ids = new Set((last ? last.actions : []).concat(m.actions || []));
      const fromLast = last ? lateFirst(mtgTasks(last)) : [], older = lateFirst(openTasks().filter((t) => !ids.has(t.id)));
      inner = H("Last meeting's tasks", "Did each person do what they promised? Late one: ask why, agree a new date.")
        + `<div class="body"><div class="mt-card" style="width:100%">${last ? `<div class="mt-gh first">${dayL(last.startedAt).toUpperCase()} · ${typeName(last).toUpperCase()}<span>· ${plural(fromLast.length, "task")}</span></div>${fromLast.map((t) => row(t, now)).join("") || none}` : '<div class="mt-none">No closed meeting yet.</div>'}
          <div class="mt-gh">OLDER TASKS STILL OPEN<span>· ${older.length}</span></div>${older.map((t) => row(t, now, { mtg: meetingOf(t.id) })).join("") || none}</div></div>`;
    } else if (key === "tp") {
      // M23-M26 the Team Performance section itself, live, from the same code; its clicks stay in the meeting.
      const tab = ["people", "person", "reasons"].includes(S.mtpTab) ? S.mtpTab : "people", page = RB.sections.app.render(tab);
      inner = H("Team Performance", "The same screen as the Team Performance section, live. Clicks stay in the meeting.")
        + `<div class="mt-tpm"><div class="mt-tptabs">${[["people", "Overview"], ["person", "Person"], ["reasons", "Late reasons"]].map(([k, l]) => `<button class="${tab === k ? "on" : ""}" data-mtp="${k}">${l}</button>`).join("")}<span class="sp"></span>${page.tabsExtra || ""}</div>${page.html}</div>`;
    } else if (key === "points") inner = vPoints(m);
    else if (key === "readback") {
      const ts = mtgTasks(m), ok = ts.filter((t) => (m.agreed || {})[t.id]).length;
      inner = H("Read-back", 'Read each task aloud. The person says "yes, mine". Tap Agreed. ✎ fixes a wrong person or date.', `<span class="mt-cnt2">${ok} of ${ts.length} agreed</span>`)
        + `<div class="body"><div class="mt-card" style="width:100%">${ts.map((t) => { const on = (m.agreed || {})[t.id]; return row(t, now, { x: { chip: `<button class="tp-st due mt-fix" data-fix="${t.id}" aria-label="Fix person or date">${t.due ? "Due " + dayL(t.due) : "No date"} <span>✎</span></button>`, btn: `<button class="mt-ag ${on ? "on" : ""}" data-agree="${t.id}" aria-pressed="${!!on}">${on ? "✓ Agreed" : "Agreed"}</button>` } }); }).join("") || '<div class="mt-none">No tasks yet in this meeting. Use + Task below.</div>'}</div></div>`;
    } else inner = vClose(m, now);
    const fresh = RUN.fresh; RUN.fresh = false;
    return `<div class="run">${stepBar()}<div class="mt-step${fresh ? " in" : ""}">${inner}</div><div style="flex:1"></div>${pinBar(m)}</div>`;
  }
  // ---- step: Today's points (M13-M18)
  function vPoints(m) {
    const open = pointsToday(m), fromLast = open.filter((p) => p.parkedIn || (p.src === "meeting" && p.mtg !== m.id)), noted = open.filter((p) => !fromLast.includes(p) && p.src === "phone"), raised = open.filter((p) => !fromLast.includes(p) && !noted.includes(p));
    const done = D.points.filter((p) => p.handledIn === m.id || (p.status === "open" && p.parkedIn === m.id));
    const tag = (p) => ((p.moves || 0) >= 2 ? `<span class="tp-st amb mt-tag">Moved ${p.moves}×</span>` : "");
    const pmtg = (p) => D.meetings.find((x) => x.id === (p.parkedIn || p.mtg));
    const pt = (p, who) => `<div class="mt-pt"><div>${esc(p.text)}${tag(p)}<small>${who}</small></div><div class="mt-pb"><button data-pt="${p.id}:task">Make task</button><button data-pt="${p.id}:note">Add to notes</button><button data-pt="${p.id}:next">Next meeting</button></div></div>`;
    const gh = (t, n, f) => `<div class="mt-gh${f ? " first" : ""}">${t}<span>· ${n}</span></div>`;
    let h = "";
    if (fromLast.length) h += gh("FROM LAST MEETING", fromLast.length, !h) + fromLast.map((p) => pt(p, "Parked by the meeting · " + (pmtg(p) ? dayL(pmtg(p).startedAt) : dayL(p.parkedAt || p.at)))).join("");
    if (noted.length) h += gh("NOTED BEFORE THE MEETING", noted.length, !h) + noted.map((p) => pt(p, esc(first(p.byName || "")) + " · from the phone · " + dayL(p.at) + ", " + clk(p.at))).join("");
    if (raised.length) h += gh("RAISED TODAY", raised.length, !h) + raised.map((p) => pt(p, "Raised in step " + (p.step || "?") + " · " + esc(p.stepName || ""))).join("");
    if (!h) h = '<div class="mt-none">No points waiting. When someone raises one, press + Point below.</div>';
    if (done.length) h += gh("HANDLED IN THIS MEETING", done.length) + done.map((p) => { const t = p.taskId && D.tasks.find((x) => x.id === p.taskId);
      const res = p.status === "task" ? "→ Task" + (t ? " for " + esc(first(t.toName)) : "") : p.status === "note" ? "→ Notes" : "→ Next meeting";
      return `<div class="mt-pt grey"><div>${esc(p.text)}<small>${res}</small></div><div class="mt-pb">${p.status === "open" ? `<button data-pt="${p.id}:undo">Undo</button>` : ""}</div></div>`; }).join("");
    return H("Today's points", "Points from last meeting, noted before, or raised today with + Point. Ask each person: any point or problem?")
      + `<div class="body"><div class="mt-card" style="width:100%">${h}<div class="foot" style="margin-top:10px">Points not handled stay for the next meeting.</div></div></div>`;
  }
  // ---- step: Minutes and close (M22, M28, M29)
  function vClose(m, now) {
    const ps = attPeople(m).map((p) => p.uid), away = ps.filter((u) => !["present"].includes(attOf(m, u))), unset = away.filter((u) => attOf(m, u) === "notyet");
    const ts = mtgTasks(m), ns = m.notes || [], used = Math.round((now - m.startedAt) / 60000);
    const ok = (t) => ((m.agreed || {})[t.id] ? '<span class="tp-st grn">✓ Agreed</span>' : "");
    const left = `<div class="mt-mcl"><div class="mt-card mt-catt" data-keep="att"><div class="mt-mh">ATTENDANCE${unset.length ? ` <span class="mt-warn">· ${unset.length} of ${away.length} still to settle</span>` : ""}</div>
        ${away.length ? `<div class="mt-2col">${away.map((u) => attRow(m, u, ["late", "leave", "absent"])).join("")}</div>` : '<div class="mt-none">Everyone was here.</div>'}<div class="mt-att" style="margin-top:8px">${attText(m, true).replace("Not here yet:", "Not settled:")}</div></div>
      <div class="mt-card mt-cnotes"><div class="mt-mh">NOTES · ${ns.length}</div><div class="mt-sc" data-keep="notes">${ns.map((n) => `<div class="mt-line">${esc(n.text)}</div>`).join("") || none}</div></div>
      <div class="mt-card mt-ctasks"><div class="mt-mh">TASKS · ${ts.length}</div><div class="mt-sc" data-keep="tasks">${ts.map((t) => row(t, now, { x: { chip: `<span class="tp-st due">${t.due ? "Due " + dayL(t.due) : "No date"}</span>`, btn: ok(t) } })).join("") || none}</div></div></div>`;
    const names = unset.map((u) => first((member(u) || {}).name)).join(", ");
    const right = `<div class="mt-mcr">${waCard(m)}<div class="mt-card" style="text-align:center"><div class="muted" style="font-size:13px">${used} of ${m.plannedMin} min used · ${plural(ts.length, "task")} · ${plural(ns.length, "note")}</div>
      <button class="bigbtn btnp" style="width:100%;margin-top:10px" data-close="1" ${unset.length ? "disabled" : ""}>Close and lock minutes</button>${unset.length ? `<div class="foot">Settle ${esc(names)} above first</div>` : `<div class="foot">${openMin() ? "Stays open for changes " + openMin() + " min after Close." : "Locks at Close."}</div>`}</div></div>`;
    return H("Minutes and close", "Settle attendance, check the minutes, share, then close.") + `<div class="body mt-mc">${left}${right}</div>`;
  }

  // ------------------------------------------------------------------ settings
  /** Late reasons editor (28 Nov T7: lives in Settings › Phone app settings › Task rules). */
  function lateReasonsHtml() {
    const rc = reasonsCfg(), used = {}; const now = Date.now();
    items().forEach((x) => (x.reasons || []).forEach((r) => { if (r.at > now - 28 * DAY) used[r.r] = (used[r.r] || 0) + 1; }));
    // Settings redesign (27 Nov): tinted rows, small grey buttons; on a phone the buttons show only their icon.
    const btn = (a, ic, l, n) => `<button class="st-b edit-only" data-rr="${a}" aria-label="${l} ${esc(n)}">${RB.lineIcon(ic)}<span>${l}</span></button>`;
    const col = (k, title) => `<div class="card st-card"><h4 class="st-h">${title}</h4>${rc[k].map((r, i) => `<div class="st-row ${k === "outside" ? "grey" : ""} ${r.retired ? "ret" : ""}"><span class="t">${esc(r.name)}</span><span class="u">${r.retired ? "Retired" : "Used " + (used[r.name] || 0)}</span>${r.retired ? btn(k + ":" + i + ":back", "undo", "Bring back", r.name) : btn(k + ":" + i + ":rename", "pen", "Rename", r.name) + btn(k + ":" + i + ":retire", "bin", "Retire", r.name)}</div>`).join("")}
      <div class="st-add edit-only"><input id="add_${k}" placeholder="New reason" aria-label="New reason"><button class="btnp" data-radd="${k}">+ Add</button></div></div>`;
    return `<div class="st-2">${col("own", "Their own · <span>counted in the score</span>")}${col("outside", "Outside · <span>shown grey, not counted</span>")}</div><div class="st-note">Retired reasons leave the phone list but stay on old tasks, so past charts never change. "Other" is always last on the phone and asks for a short note.</div>`;
  }
  /** Settings › Meetings: when each meeting is, who joins it, and what its Team Performance step shows (29 Nov N3, N5, N6, N8). */
  function whenWhoHtml() {
    const DN = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"], WK = [6, 0, 1, 2, 3, 4, 5], ppl = team();
    const tsel = (type) => { const c = mtTimes(type); let o = ""; for (let x = 7 * 60; x <= 22 * 60; x += 30) o += `<option value="${x}" ${Number(c.at) === x ? "selected" : ""}>${hm(x)}</option>`; return `<select class="mt-sel" data-mtat="${type}" aria-label="${type === "daily" ? "Daily" : "Weekly"} meeting time">${o}</select>`; };
    const d = mtTimes("daily"), w = mtTimes("weekly");
    const ticks = WK.map((k) => { const on = (d.days || []).map(Number).includes(k); return `<button class="tp-chip mt-tick ${on ? "on" : ""}" data-mtday="${k}" aria-pressed="${on}">${DN[k]}</button>`; }).join("");
    const wday = `<select class="mt-sel" data-mtwday="1" aria-label="Weekly meeting day">${WK.map((k) => `<option value="${k}" ${Number(w.day) === k ? "selected" : ""}>${DN[k]}</option>`).join("")}</select>`;
    const who = (type) => { const ids = joinIds(type), any = ppl.some((p) => ids.includes(p.uid));
      return `<div class="card st-card"><h4 class="st-h">Who joins the ${type} meeting · <span>${any ? ppl.filter((p) => ids.includes(p.uid)).length + " people" : "the whole team"}</span></h4><div class="mt-ticks">${ppl.map((p) => { const on = ids.includes(p.uid); return `<button class="tp-chip mt-tick ${on ? "on" : ""}" data-mtjoin="${type}:${esc(p.uid)}" aria-pressed="${on}">${on ? "✓ " : ""}${esc(first(p.name))}</button>`; }).join("") || '<span class="muted">No active team members yet.</span>'}</div><div class="st-note">Attendance and the + Task person list show only these people. While nobody is ticked, the whole team shows.</div></div>`; };
    return `<div class="st-2" style="margin-top:12px"><div class="card st-card"><h4 class="st-h">Daily meeting</h4>${RB.stField("Time", "When the daily meeting starts. + Task › Next meeting gives this time.", tsel("daily"))}${RB.stField("Days", "The days the daily meeting is held. Holidays are skipped by themselves.", `<div class="mt-ticks">${ticks}</div>`)}</div>
      <div class="card st-card"><h4 class="st-h">Weekly meeting</h4>${RB.stField("Day", "The day the weekly meeting is held. If it falls on a holiday, Next meeting moves to the next week.", wday)}${RB.stField("Time", "When the weekly meeting starts. + Task › Next meeting gives this time.", tsel("weekly"))}</div></div>
      <div class="st-2" style="margin-top:12px">${who("daily")}${who("weekly")}</div>
      <div class="card st-card" style="margin-top:12px">${RB.stSwitch("chart", "Team Performance step shows only this meeting's people", "On: step Team Performance in a meeting shows only the people of that meeting. Off: it shows everyone. The Team Performance section outside meetings always shows everyone.", 'data-mttp="1"', tpOnlyOn())}</div>`;
  }
  function vSettings() {
    let body = "";
    if (S.settingsTab === "red") {
      const R = red(), HINT = { overdue: "Tasks past their deadline and still not done. Example: 3 = a person with 3 or more shows red.", late: "Tasks finished after their deadline in the period shown.", moved: "Tasks whose deadline was moved or extended in the period shown.", noDate: "Tasks still waiting for a deadline to be picked.", avgLate: "On average, how many days late a person's late tasks were finished." };
      const r = (k, l) => RB.stField(l, HINT[k], `<input class="num" type="number" min="1" value="${R[k]}" data-red="${k}" data-st="red_${k}" aria-label="${l}">`);
      body = `<div class="stcols one"><div class="card st-card"><h4 class="st-h">A number turns red at or above</h4>${r("overdue", "Still overdue")}${r("late", "Late")}${r("moved", "Moved / extended")}${r("noDate", "No date")}${r("avgLate", "Avg days late")}<button class="edit-only st-hidden" data-savered="1" data-st-save="1">Save</button></div></div>`;
    } else if (S.settingsTab === "steps") {
      const col = (type) => { const st = stepsFor(type), n = st.length; return `<div class="card st-card"><h4 class="st-h">${type === "daily" ? "Daily" : "Weekly"} · <span>${st.filter((s) => s[2]).reduce((p, s) => p + Number(s[1]), 0)} min</span></h4>${st.map((s, i) => { const close = s[0] === "close", nm = STEP_NAMES[s[0]];
        return `<div class="st-row ${s[2] ? "" : "grey"}"><span class="mv edit-only">${close ? "" : `<button class="st-b" data-mv="${type}:${i}:-1" aria-label="Move ${nm} up" ${i === 0 ? "disabled" : ""}>↑</button><button class="st-b" data-mv="${type}:${i}:1" aria-label="Move ${nm} down" ${i >= n - 2 ? "disabled" : ""}>↓</button>`}</span><span class="t">${nm}</span><input class="num" type="number" min="1" value="${s[1]}" data-min="${type}:${i}" data-st="min_${type}_${s[0]}" aria-label="Minutes for ${nm}"><span class="u">min</span>${close ? '<span class="u mt-always">Always on</span>' : `<button class="sw ${s[2] ? "on" : ""}" role="switch" aria-checked="${!!s[2]}" aria-label="${nm} on" data-on="${type}:${i}"></button>`}</div>`; }).join("")}</div>`; };
      body = `<div class="st-2">${col("daily")}${col("weekly")}</div><div class="st-note">↑ ↓ change the order · minutes per step · the switch turns a step on or off. Minutes and close is always on and always last.</div>
        <div class="card st-card" style="margin-top:12px"><h4 class="st-h">After the meeting</h4>${RB.stField("Minutes stay open after Close", "Time to add a note or task someone remembers at the door. A countdown shows on Past meetings, with Lock now. Then the minutes lock for good. 0 = they lock at Close.", `<input class="num" type="number" min="0" max="240" value="${openMin()}" data-openmin="1" data-st="openmin" aria-label="Minutes stay open after Close"><span class="u">min</span>`)}</div>
        <button class="edit-only st-hidden" data-savesteps="1" data-st-save="1">Save</button>
        ${whenWhoHtml()}`;
    } else {
      body = `<div class="stcols one"><div class="card st-card"><h4 class="st-h">Off for now</h4><div class="muted" style="line-height:1.5">Switched off until the team is used to the meetings. Everything is already being saved, so when it comes on it will have weeks of history. The four agreed rules: one fair score for everyone (moves and No date cost points), a minimum of 5 tasks to be ranked, outside reasons not counted, and a trend arrow against the last 4 weeks.</div></div></div>`;
    }
    return `<div class="body" style="flex-direction:column">${body}</div>`;
  }

  // ------------------------------------------------------------------ dialogs
  function closeModal() { $modal.innerHTML = ""; }
  function alertBox(t) { $modal.innerHTML = `<div class="back"><div class="dlg"><div>${t}</div><div style="text-align:right;margin-top:12px"><button class="btnp" id="ok">OK</button></div></div></div>`; document.getElementById("ok").onclick = closeModal; }
  /** The meeting a new task or note goes to: the running one, else the one open for changes on Past meetings. */
  const target = () => curMeeting() || (S.view === "minutes" && D.meetings.find((x) => x.id === S.minutesId && isOpen(x))) || null;
  /** + Task (M10, M19, 29 Nov N1-N7): What → Who → Date → Time. fix: {id} = ✎ in Read-back (person and date only).
   *  The calendar greys that person's off days and holidays; the time list is that person's duty hours in 30-minute steps. */
  function newTask(opts) {
    opts = opts || {};
    const fx = opts.fix && D.tasks.find((t) => t.id === opts.fix), T = RB.tp, now = Date.now(), today = startOfDay(now);
    const m0 = target(), type = (m0 && m0.type) || "daily", mine = joiners(type);
    let who = fx ? fx.toUid : opts.person || null, title = fx ? fx.title : opts.title || "", day = null, when = null, viaMeet = false, all = false, cal = null;
    /** Times that person can be given on that day: his timetable hours, 30-minute steps; today hides passed ones. */
    const slots = (uid, d) => { const t = T.tt(uid), out = []; for (let x = t.start; x <= t.end; x += 30) { const at = d + x * 60000; if (at > now) out.push(at); } return out; };
    const dayOk = (uid, d) => !!uid && d >= today && !T.isOff(uid, d) && slots(uid, d).length > 0;
    const thu = (() => { for (let i = 1; i < 8; i++) { const x = T.addDays(today, i); if (new Date(x).getDay() === 4) return x; } return T.addDays(today, 1); })();
    const nextM = nextMeetingAt(type, now);
    if (fx && fx.due && dayOk(who, startOfDay(fx.due)) && slots(who, startOfDay(fx.due)).includes(fx.due)) { day = startOfDay(fx.due); when = fx.due; }
    /** A new person keeps the date and time only when they still fit him. */
    const setWho = (u) => { who = u; if (day && !dayOk(u, day)) { day = null; when = null; viaMeet = false; } else if (when && !viaMeet && !slots(u, day).includes(when)) when = null; };
    const pickDay = (d) => { day = d; when = null; viaMeet = false; };
    const calHtml = () => {
      const base = new Date(cal || day || today), y = base.getFullYear(), mo = base.getMonth(), n = new Date(y, mo + 1, 0).getDate(), lead = new Date(y, mo, 1).getDay();
      const canBack = new Date(y, mo, 1).getTime() > new Date(new Date(today).getFullYear(), new Date(today).getMonth(), 1).getTime();
      let cells = ["S", "M", "T", "W", "T", "F", "S"].map((d) => `<span class="mc-wd">${d}</span>`).join("") + "<span></span>".repeat(lead);
      for (let d = 1; d <= n; d++) { const t = new Date(y, mo, d).getTime(), ok = dayOk(who, t);
        cells += `<button class="mc-d ${day === t ? "on" : ""} ${t === today ? "tdy" : ""}" data-day="${t}" ${ok ? "" : "disabled"} aria-pressed="${day === t}" aria-label="${dayL(t)}${ok ? "" : ", can't pick"}">${d}</button>`; }
      return `<div class="mcal"><div class="mc-h"><button class="link" data-calm="-1" ${canBack ? "" : "disabled"} aria-label="Last month">‹</button><b>${base.toLocaleDateString("en-GB", { month: "long", year: "numeric" })}</b><button class="link" data-calm="1" aria-label="Next month">›</button></div><div class="mc-g">${cells}</div></div>`;
    };
    const draw = () => {
      const list = all || (who && !mine.some((p) => p.uid === who)) ? team() : mine, more = team().length > mine.length && list === mine;
      const sc = [["Tmrw", T.addDays(today, 1)], ["Thu", thu]].map(([l, d]) => `<button class="pk ${day === d && !viaMeet ? "on" : ""}" data-sday="${d}" ${dayOk(who, d) ? "" : "disabled"}>${l}</button>`).join("")
        + (nextM ? `<button class="pk ${viaMeet ? "on" : ""}" data-nextm="1" ${who && dayOk(who, startOfDay(nextM)) ? "" : "disabled"}>Next meeting</button>` : "");
      const times = day && !viaMeet ? `<div class="lbl">TIME</div><select id="atm" aria-label="Pick a time"><option value="">Pick a time</option>${slots(who, day).map((t) => `<option value="${t}" ${when === t ? "selected" : ""}>${clk(t)}</option>`).join("")}</select>` : "";
      const nm = who ? first(member(who).name) : "";
      $modal.innerHTML = `<div class="back"><div class="dlg"><b style="font-size:19px">${fx ? "Fix person or date" : "New task"}</b><div class="foot" style="margin-top:2px">${esc(fx ? fx.title : opts.from || "Agreed in the meeting")}</div>
        ${fx ? "" : `<div class="lbl">WHAT</div><input id="aw" style="width:100%" placeholder="What will be done" value="${esc(title)}" aria-label="What will be done">`}
        <div class="lbl">WHO</div><div>${list.map((p) => `<button class="pk ${who === p.uid ? "on" : ""}" data-who="${p.uid}" aria-pressed="${who === p.uid}">${esc(first(p.name))}</button>`).join("")}${more ? '<button class="link mt-all" data-allp="1">Show everyone</button>' : ""}</div>
        <div class="lbl">DATE</div>${who ? `<div>${sc}</div>${calHtml()}<div class="foot">Grey days: ${esc(nm)}'s off days and holidays.</div>` : '<div class="foot">Pick who first.</div>'}
        ${viaMeet ? `<div class="foot" style="margin-top:6px">Next ${type} meeting: <b>${dayL(when)}, ${clk(when)}</b></div>` : times}
        <div class="foot" style="margin-top:12px">${who ? "Goes to " + esc(nm) + "'s phone as a task from you · 🤝 Meeting" + (when ? " · due " + dayL(when) + ", " + clk(when) : "") : "Pick who"}</div>
        <div style="display:flex;justify-content:flex-end;gap:16px;margin-top:12px"><button class="link" id="ac">Cancel</button><button class="btnp" id="ag" ${who && when && (fx || title.trim()) ? "" : "disabled"}>${fx ? "Save" : "Give task"}</button></div></div></div>`;
      const aw = document.getElementById("aw");
      if (aw) { aw.oninput = () => { title = aw.value; document.getElementById("ag").disabled = !(who && when && title.trim()); }; if (!who) { aw.focus(); aw.setSelectionRange(title.length, title.length); } }
      const on = (sel, fn) => $modal.querySelectorAll(sel).forEach((e) => (e.onclick = (ev) => { ev.preventDefault(); if (!e.disabled) { fn(e); draw(); } }));
      on("[data-who]", (e) => setWho(e.dataset.who));
      on("[data-allp]", () => (all = true));
      on("[data-sday]", (e) => { pickDay(Number(e.dataset.sday)); cal = day; });
      on("[data-day]", (e) => pickDay(Number(e.dataset.day)));
      on("[data-nextm]", () => { day = startOfDay(nextM); when = nextM; viaMeet = true; cal = day; });
      on("[data-calm]", (e) => { const b = new Date(cal || day || today); cal = new Date(b.getFullYear(), b.getMonth() + Number(e.dataset.calm), 1).getTime(); });
      const tm = document.getElementById("atm"); if (tm) tm.onchange = () => { when = Number(tm.value) || null; draw(); };
      document.getElementById("ac").onclick = closeModal;
      document.getElementById("ag").onclick = async () => {
        document.getElementById("ag").disabled = true;
        try {
          if (fx) { await Store.fixAction(fx.id, who, when); closeModal(); render(); return; }
          const m = target();
          const id = await Store.addAction(who, title, when, opts.from);
          if (m) { m.actions = (m.actions || []).concat(id); if (RUN) m.taskStep = Object.assign({}, m.taskStep || {}, { [id]: RUN.i + 1 }); if (m.closedAt) m.changedAt = Date.now(); await Store.saveMeeting(m); }
          if (opts.onSaved) await opts.onSaved(id);
          closeModal(); render();
        } catch (e) { alertBox("Couldn't save: " + esc(e.message || e)); }
      };
    };
    draw();
  }
  function quickLine() {
    $modal.innerHTML = `<div class="back"><div class="dlg"><b style="font-size:19px">New note</b><div class="foot">A decision with no task is written as a note too.</div><div class="lbl">NOTE</div><textarea id="ql" rows="3" style="width:100%" aria-label="Note"></textarea>
      <div style="display:flex;justify-content:flex-end;gap:16px;margin-top:12px"><button class="link" id="qc">Cancel</button><button class="btnp" id="qs">Add</button></div></div></div>`;
    const t = document.getElementById("ql"); t.focus();
    document.getElementById("qc").onclick = closeModal;
    document.getElementById("qs").onclick = async () => { const v = t.value.trim(); if (!v) return; closeModal(); await saveCur((m) => (m.notes = (m.notes || []).concat({ at: Date.now(), text: v, step: RUN.i + 1 }))); };
  }
  /** + Point (M16, M18): just the text; it waits in Today's points under Raised today. */
  function newPoint() {
    const m = curMeeting(); if (!m) return;
    const ps = stepNo("points");
    $modal.innerHTML = `<div class="back"><div class="dlg" style="width:440px"><b style="font-size:19px">+ Point</b><div class="lbl">THE POINT</div><input id="pq" style="width:100%" aria-label="The point">
      <div class="foot">${ps ? `It waits in step ${ps}, ${STEP_NAMES.points}, under Raised today.` : "It moves to the next meeting."}</div>
      <div style="display:flex;justify-content:flex-end;gap:16px;margin-top:14px"><button class="link" id="pc">Cancel</button><button class="btnp" id="ps">Add point</button></div></div></div>`;
    const t = document.getElementById("pq"); t.focus();
    document.getElementById("pc").onclick = closeModal;
    document.getElementById("ps").onclick = async () => {
      const v = t.value.trim(); if (!v) return;
      const me = member(RB.uidOf()) || {};
      closeModal();
      await Store.put("points", RB.id(), { text: v, src: "meeting", mtg: m.id, step: RUN.i + 1, stepName: STEP_NAMES[RUN.steps[RUN.i].key], by: RB.uidOf(), byName: me.name || "", at: Date.now(), status: "open", moves: 0, parks: [] });
      render();
    };
  }
  /** A point's buttons: Make task · Add to notes · Next meeting (and Undo for Next meeting). */
  async function pointAct(id, act) {
    const p = D.points.find((x) => x.id === id), m = curMeeting(); if (!p || !m) return;
    const now = Date.now(), put = (data) => Store.put("points", id, data, true);
    if (act === "task") return newTask({ title: p.text, from: "From a point" + (p.byName && p.src === "phone" ? " by " + first(p.byName) : ""), onSaved: (tid) => put({ status: "task", taskId: tid, handledIn: m.id, handledAt: now }) });
    if (act === "note") { m.notes = (m.notes || []).concat({ at: now, text: p.text, step: RUN.i + 1 }); await Store.saveMeeting(m); await put({ status: "note", handledIn: m.id, handledAt: now }); }
    else if (act === "next") { const parks = (p.parks || []).concat({ mtg: m.id, at: now }); await put({ parks, moves: parks.length, parkedIn: m.id, parkedAt: now }); }
    else if (act === "undo") { const parks = (p.parks || []).filter((x) => x.mtg !== m.id), l = parks[parks.length - 1]; await put({ parks, moves: parks.length, parkedIn: l ? l.mtg : null, parkedAt: l ? l.at : null }); }
    render();
  }
  function share(id) {
    const m = D.meetings.find((x) => x.id === id); if (!m) return;
    window.open("https://wa.me/?text=" + encodeURIComponent(minutesText(m)), "_blank", "noopener");
    m.sharedAt = Date.now(); Store.saveMeeting(m).then(render);
  }
  async function closeMeeting() {
    const m = curMeeting(); if (!m) return;
    const now = Date.now();
    // M8 points nobody handled are never lost: they move to the next meeting.
    await Promise.all(pointsToday(m).map((p) => { const parks = (p.parks || []).concat({ mtg: m.id, at: now }); return Store.put("points", p.id, { parks, moves: parks.length, parkedIn: m.id, parkedAt: now }, true); }));
    m.closedAt = now; delete m.step; await Store.saveMeeting(m);
    S.minutesId = m.id; RUN = null; S.mtype = "all"; S.mq = ""; RB.go("meetings", "minutes");
  }
  function step(d) {
    const go = () => { RUN.i = Math.max(0, Math.min(RUN.steps.length - 1, RUN.i + d)); RUN.stepStart = Date.now(); RUN.fresh = true; S.mToday = false; S.tpSel = null; S.tpOpen = null;
      const m = curMeeting(); if (m) { m.step = RUN.i; Store.saveMeeting(m); } render(); top(); };
    const m = curMeeting();
    if (d > 0 && m && RUN.steps[RUN.i].key === "readback") {
      const left = mtgTasks(m).filter((t) => !(m.agreed || {})[t.id]).length;
      if (left) return RB.confirm(`${plural(left, "task")} not agreed yet. Go on anyway?`, "Go on", go);
    }
    go();
  }

  function bind() {
    const on = (sel, fn) => $app.querySelectorAll(sel).forEach((e) => (e.onclick = (ev) => { ev.preventDefault(); fn(e, ev); }));
    on("[data-start]", (e) => startMeeting(e.dataset.start));
    on("[data-continue]", (e) => { const m = D.meetings.find((x) => x.id === e.dataset.continue); if (m) run(m, m.step || 0); });
    on("[data-step]", (e) => step(Number(e.dataset.step)));
    on("[data-newtask]", () => newTask());
    on("[data-quick]", () => quickLine());
    on("[data-newpoint]", () => newPoint());
    on("[data-fix]", (e) => newTask({ fix: e.dataset.fix }));
    on("[data-pt]", (e) => { const [id, act] = e.dataset.pt.split(":"); pointAct(id, act); });
    on("[data-today]", () => {
      // M18 slides up from the bottom bar in place (transform/opacity, no redraw)
      S.mToday = !S.mToday;
      const p = document.getElementById("mtoday"); if (p) { p.classList.toggle("on", S.mToday); p.setAttribute("aria-hidden", String(!S.mToday)); }
      $app.querySelectorAll(".mt-tbtn").forEach((b) => { b.classList.toggle("on", S.mToday); b.setAttribute("aria-expanded", String(S.mToday)); const s = b.querySelector("span"); if (s) s.textContent = S.mToday ? "▴" : "▾"; });
    });
    on("[data-att]", (e) => { const [u, v] = e.dataset.att.split(":"); saveCur((m) => (m.attendance = Object.assign({}, m.attendance || {}, { [u]: v }))); });
    on("[data-agree]", (e) => saveCur((m) => { m.agreed = Object.assign({}, m.agreed || {}); m.agreed[e.dataset.agree] = !m.agreed[e.dataset.agree]; }));
    on("[data-share]", (e) => share(e.dataset.share));
    on("[data-close]", (e) => { if (!e.disabled) closeMeeting(); });
    on("[data-mtp]", (e) => { S.mtpTab = e.dataset.mtp; S.tpSel = null; S.tpOpen = null; render(); });
    const tpm = $app.querySelector(".mt-tpm"); if (tpm) RB.sections.app.bind(tpm);
    // Timeline on meeting task rows (the Team Performance mirror handles its own)
    $app.querySelectorAll("[data-tptl]").forEach((e) => { if (e.closest(".mt-tpm")) return; e.onclick = (ev) => { ev.preventDefault(); S.tpOpen = S.tpOpen === e.dataset.tptl ? null : e.dataset.tptl; S._tpFresh = S.tpOpen; render(); S._tpFresh = null; }; });
    // Past meetings
    on("[data-minutes]", (e) => { S.minutesId = e.dataset.minutes; S.tpOpen = null; render(); });
    on("[data-mtype]", (e) => { S.mtype = e.dataset.mtype; render(); });
    on("[data-lock]", (e) => { const m = D.meetings.find((x) => x.id === e.dataset.lock); if (m) { m.lockedAt = Date.now(); Store.saveMeeting(m).then(render); } });
    on("[data-addnote]", async () => {
      const inp = document.getElementById("addNote"), v = inp.value.trim(); if (!v) return;
      const m = D.meetings.find((x) => x.id === S.minutesId); if (!m || !isOpen(m)) return;
      m.notes = (m.notes || []).concat({ at: Date.now(), text: v }); m.changedAt = Date.now(); await Store.saveMeeting(m); render();
    });
    const mq = document.getElementById("mq"); if (mq) mq.oninput = () => { S.mq = mq.value; render(); const n = document.getElementById("mq"); n.focus(); n.setSelectionRange(n.value.length, n.value.length); };
    // Meeting tasks
    on("[data-mtsort]", (e) => { S.mtSort = e.dataset.mtsort; render(); });
    on("[data-mtwho]", (e) => { S.mtWho = e.dataset.mtwho; render(); });
    // settings
    reasonsBind(on);
    on("[data-savered]", () => { const r = {}; $app.querySelectorAll("[data-red]").forEach((i) => (r[i.dataset.red] = Math.max(1, Number(i.value) || 1))); Store.saveConfig("meeting", Object.assign({}, D.cfg || {}, { red: r })).then(() => RB.stDone()); });
    let stepsDraft = null;
    const draft = () => (stepsDraft = stepsDraft || { daily: stepsFor("daily"), weekly: stepsFor("weekly") });
    on("[data-mv]", (e) => { const [t, i, d] = e.dataset.mv.split(":"); const s = draft()[t], a = Number(i), b = a + Number(d); if (b < 0 || b >= s.length - 1) return; [s[a], s[b]] = [s[b], s[a]]; Store.saveConfig("meeting", Object.assign({}, D.cfg || {}, { steps: draft() })).then(render); });
    on("[data-savesteps]", () => {
      const s = draft();
      $app.querySelectorAll("[data-min]").forEach((i) => { const [t, k] = i.dataset.min.split(":"); s[t][Number(k)][1] = Math.max(1, Number(i.value) || 1); });
      const om = $app.querySelector("[data-openmin]"), n = om ? Math.max(0, Math.min(240, Math.round(Number(om.value)))) : openMin();
      Store.saveConfig("meeting", Object.assign({}, D.cfg || {}, { steps: s, openMin: Number.isFinite(n) ? n : 30 })).then(() => RB.stDone());
    });
    // Settings › Meetings: days, times, who joins and the Team Performance switch save at once.
    const saveCfg = (data) => Store.saveConfig("meeting", Object.assign({}, D.cfg || {}, data)).then(() => { render(); RB.stSaved(); });
    const times = (type, ch) => Object.assign({}, (D.cfg && D.cfg.times) || {}, { [type]: Object.assign(mtTimes(type), ch) });
    on("[data-mtday]", (e) => { const k = Number(e.dataset.mtday), ds = mtTimes("daily").days.map(Number), nd = ds.includes(k) ? ds.filter((x) => x !== k) : ds.concat(k); if (nd.length) saveCfg({ times: times("daily", { days: nd.sort() }) }); });
    $app.querySelectorAll("[data-mtat]").forEach((e) => (e.onchange = () => saveCfg({ times: times(e.dataset.mtat, { at: Number(e.value) }) })));
    $app.querySelectorAll("[data-mtwday]").forEach((e) => (e.onchange = () => saveCfg({ times: times("weekly", { day: Number(e.value) }) })));
    on("[data-mtjoin]", (e) => { const [type, uid] = e.dataset.mtjoin.split(":"), ids = joinIds(type); saveCfg({ joins: Object.assign({}, (D.cfg && D.cfg.joins) || {}, { [type]: ids.includes(uid) ? ids.filter((x) => x !== uid) : ids.concat(uid) }) }); });
    on("[data-mttp]", () => saveCfg({ tpOnlyMeeting: !tpOnlyOn() }));
    // A step's switch saves at once (Settings redesign J3); typed minutes still wait for the Save bar.
    on("[data-on]", (e) => { const [t, k] = e.dataset.on.split(":"), s = draft(); s[t][Number(k)][2] = !s[t][Number(k)][2]; Store.saveConfig("meeting", Object.assign({}, D.cfg || {}, { steps: s })).then(() => { render(); RB.stSaved(); }); });
  }
  function reasonsBind(on) {
    const saveReasons = (rc) => Store.saveConfig("reasons", { own: rc.own, outside: rc.outside, updatedAt: Date.now() }).then(render);
    on("[data-rr]", (e) => {
      const [k, i, act] = e.dataset.rr.split(":"), rc = reasonsCfg(), r = rc[k][Number(i)];
      if (act === "retire") r.retired = true; else if (act === "back") delete r.retired;
      else if (act === "rename") { const n = prompt("New name", r.name); if (!n || !n.trim()) return; rc[k].push({ name: n.trim() }); r.retired = true; }
      saveReasons(rc);
    });
    on("[data-radd]", (e) => { const k = e.dataset.radd, v = document.getElementById("add_" + k).value.trim(); if (!v) return; const rc = reasonsCfg(); rc[k].push({ name: v }); saveReasons(rc); });
  }
  // The meeting clock and the "locks in N min" countdown tick without redrawing the page.
  setInterval(() => {
    const c = document.getElementById("clk");
    if (c && RUN && curMeeting()) { const k = clockNow(); c.textContent = k.txt; c.className = "clk" + (k.over ? " over" : ""); }
    const l = document.getElementById("mlock"), m = l && D.meetings.find((x) => x.id === S.minutesId);
    if (m) { const left = m.closedAt + openMin() * 60000 - Date.now(); if (left <= 0) render(); else l.textContent = "locks in " + Math.max(1, Math.ceil(left / 60000)) + " min"; }   // at 0 it redraws locked
  }, 1000);

  RB.meet = {
    running: () => !!RUN,
    /** The people the Team Performance step shows while a meeting runs (Settings switch, starts ON); null = everyone. */
    tpOnly: () => { const m = RUN && S.sec === "meetings" && RUN.steps[RUN.i].key === "tp" && tpOnlyOn() && curMeeting(); return m ? new Set(Object.keys(m.attendance || {})) : null; },
    html(view) {
      if (RUN && view !== "settings") return vRun();
      const v = { actions: vActions, minutes: vMinutes, settings: vSettings, home: vHome }[view] || vHome;
      return v();
    },
    bind(root) { $app = root; bind(); },
    lateReasonsHtml,
    lateReasonsBind(root) { $app = root; reasonsBind((sel, fn) => root.querySelectorAll(sel).forEach((e) => (e.onclick = (ev) => { ev.preventDefault(); fn(e, ev); }))); },
    minutesText,
  };

  // Meetings page: left menu like Settings (M12), each item with one line; a running meeting fills the page (M2, M3).
  const MENU = { home: ["alarm", "Daily or weekly"], minutes: ["log", "Notes and tasks"], actions: ["steps", "Pending, from all meetings"] };
  const viewOnly = () => RB.level("meetings") !== "edit" && !RB.isOwner();
  /** "View": only the meetings he was in and the tasks on him (M2). */
  function asViewer(fn) {
    const sd = D.meetings, st = D.tasks, me = RB.uidOf();
    D.meetings = sd.filter((m) => m.closedAt && m.attendance && m.attendance[me]);
    D.tasks = st.filter((t) => t.meeting && t.toUid === me);
    try { return fn(); } finally { D.meetings = sd; D.tasks = st; }
  }
  const keep = {};   // scroll spots of the boxes that scroll on their own (step 6 bubbles, lists), kept through redraws
  RB.sections.meetings = {
    noHead: true,
    groups: (tabs) => { const n = viewOnly() ? asViewer(() => openTasks().length) : openTasks().length;
      return [["", tabs.map(([k, l]) => [k, l, RB.lineIcon(MENU[k][0]), "", MENU[k][1], k === "actions" && n ? String(n) : ""])]]; },
    render(view) {
      const sig = (RUN ? "run" + RUN.i : view) + "/" + S.minutesId;
      if (keep.sig === sig) document.querySelectorAll("#content [data-keep]").forEach((e) => (keep[e.dataset.keep] = e.scrollTop));
      else Object.keys(keep).forEach((k) => delete keep[k]);
      keep.sig = sig;
      const html = viewOnly() ? asViewer(() => RB.meet.html(view === "minutes" ? "minutes" : "actions")) : RB.meet.html(view);
      return { html, title: "Meetings", sub: "Daily and weekly meetings, tasks and minutes",
        afterBind: () => document.querySelectorAll("#content [data-keep]").forEach((e) => { if (keep[e.dataset.keep]) e.scrollTop = keep[e.dataset.keep]; }) };
    },
  };
})();
