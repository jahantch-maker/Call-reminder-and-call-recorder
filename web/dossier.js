/* Team › Dossier (locked 25 Nov): only the owner adds, changes and deletes each person's dossier tasks, here on the web.
 * Phones only see and tick them. Data: teams/{t}/dossier/{uid} { blocks: [TeamBlock], viewers, updatedAt, by,
 * seen: { blockId: ms } (written by his phone when he taps OK), old / oldOwn: the dossier deleted on update day }.
 * A block is the phone's TeamBlock plus changedAt (ms of the last add or change), so his phone knows what is new. */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, S = RB.S, esc = RB.esc;
  const ALL = 127, MONSAT = 63, DAYN = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]; // bit i = DAYN[i] (phone order)
  const FALLBACK = { start: 11 * 60, end: 21 * 60, off: [5] };
  const hm = (m) => { m = ((m % 1440) + 1440) % 1440; const h = Math.floor(m / 60); return (h % 12 || 12) + ":" + String(m % 60).padStart(2, "0") + (h < 12 ? " AM" : " PM"); };
  const range = (b) => hm(b.minute) + " – " + hm(b.endMinute);
  const ord = (n) => n + (n % 100 >= 11 && n % 100 <= 13 ? "th" : ["th", "st", "nd", "rd"][n % 10] || "th");
  const t2m = (v) => { const m = String(v || "").match(/^(\d{1,2}):(\d{2})/); return m ? Number(m[1]) * 60 + Number(m[2]) : NaN; };
  const m2t = (n) => String(Math.floor(n / 60) % 24).padStart(2, "0") + ":" + String(n % 60).padStart(2, "0");
  const bits = (days) => [0, 1, 2, 3, 4, 5, 6].filter((i) => days & (1 << i));
  function freq(b) {
    if (b.monthDay > 0) return "Monthly · on the " + ord(b.monthDay);
    const on = bits(b.days), every = (b.everyWeeks || 1) > 1 ? " · every " + b.everyWeeks + " weeks" : "";
    if (on.length === 7) return "Daily";
    return "Weekly · " + on.map((i) => DAYN[i]).join(", ") + every;
  }
  /** Point 2 (30 Nov): the coloured Repeats badge, the small days line under it, and the extras as small icons. */
  // 30 Nov: no more Mon–Sat (Daily already skips his off day); old Mon–Sat tasks are turned into Daily (RB.dosLegacy).
  const kind = (b) => (b.monthDay > 0 ? "monthly" : (b.days & ALL) === ALL ? "daily" : "weekly");
  const KN = { daily: "Daily", weekly: "Weekly", monthly: "Monthly" };
  const daysLine = (b) => { const k = kind(b), every = (b.everyWeeks || 1) > 1 ? " · every " + b.everyWeeks + " weeks" : "";
    const ex = (b.until ? " · until " + RB.fmtShort(fromIso(b.until)) : "") + ((b.skip || []).length ? " · skips " + b.skip.length + " day" + (b.skip.length > 1 ? "s" : "") : "");
    return (k === "monthly" ? "on the " + ord(b.monthDay) : k === "weekly" ? bits(b.days).map((i) => DAYN[i]).join(", ") + every : "every day") + ex; };
  const mins = (n) => (n >= 60 ? n / 60 + " hour" : n + " min");
  const icons = (b) => [b.remindBefore > 0 && ["🔔", b.remindBefore >= 60 ? b.remindBefore / 60 + "h" : b.remindBefore + "m", "Remind him " + mins(b.remindBefore) + " before"], b.afterReview && ["📋", "", "Tick after evening review"], b.proof && ["📷", "", "Photo proof on tick"]].filter(Boolean)
    .map((x) => `<span title="${x[2]}" aria-label="${x[2]}">${x[0]}${x[1] ? `<i>${x[1]}</i>` : ""}</span>`).join("") + (b.onOffDay ? '<span class="dz-off" title="Also on his off day">+ off day</span>' : "");
  /** "9:12 AM" today, else "24 Nov". */
  const seenAt = (t) => (new Date(t).toDateString() === new Date().toDateString() ? new Date(t).toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" }) : RB.fmtShort(t));
  const say = (b) => b.title + " · " + range(b) + " · " + freq(b);

  /** Everyone whose dossier the owner sets: all active members, the owner too (J19, 25 Nov). */
  RB.dosPeople = () => D.members.filter((m) => m.status === "active").sort((a, b) => RB.first(a.name).localeCompare(RB.first(b.name)));
  const doc = (uid) => D.dossier[uid] || {};
  const blocks = (uid) => (doc(uid).blocks || []).slice().sort((a, b) => a.minute - b.minute || a.endMinute - b.endMinute);
  const unseen = (uid, b) => !!b.changedAt && !(((doc(uid).seen || {})[b.id] || 0) >= b.changedAt);
  const ttOf = (uid) => RB.ttOf(RB.seatOfUid(uid)) || FALLBACK;
  /** Same rule as the phone (TeamBlock.clashes): same days and the times overlap. Two monthly tasks share a day only on
   * the same date; the 28th to 31st count as one, as short months put them all on the last day (point 1, 30 Nov). */
  const md = (n) => Math.min(n, 28);
  const clashes = (a, b) => (a.monthDay > 0 && b.monthDay > 0 ? md(a.monthDay) === md(b.monthDay) : a.monthDay > 0 || b.monthDay > 0 || (a.days & b.days) !== 0) && a.minute < b.endMinute && b.minute < a.endMinute;
  const viewers = (uid) => { const m = RB.member(uid) || {}; return [uid, D.team.ownerUid].concat(m.managers || []).filter((x, i, a) => x && a.indexOf(x) === i); };

  async function saveBlocks(uid, list, note) {
    RB.hold = true;
    try {
      await RB.Store.put("dossier", uid, Object.assign({}, RB.DEMO ? doc(uid) : {}, { blocks: list.slice().sort((a, b) => a.minute - b.minute), viewers: viewers(uid), updatedAt: Date.now(), by: RB.uidOf() || "" }), true);
      try { await RB.log(note); } catch (e) { console.warn("log", e); }
    } finally { RB.hold = false; RB.render(); }
  }

  /** Update day (locked 25 Nov): blocks set on the phone (no changedAt) are moved to "old" and logged, once, by the owner's web. */
  RB.dosLegacy = (uid) => {
    if (!RB.isOwner() || RB.DEMO) return;
    const d = doc(uid), legacy = (d.blocks || []).filter((b) => !b.changedAt), nm = RB.first((RB.member(uid) || {}).name);
    // The tasks he made himself were deleted on his phone on update day; his phone sent the list. Logged once.
    if ((d.oldOwn || []).length && !d.oldOwnLogged) {
      RB.Store.put("dossier", uid, { oldOwnLogged: true }, true, true);
      RB.log("Dossier cleared on update day · " + nm + " · " + d.oldOwn.length + " tasks he made himself: " + d.oldOwn.map(say).join(" | ")).catch(() => {});
    }
    // 30 Nov (his choice "a"): Mon–Sat is gone; any Mon–Sat task becomes Daily, once.
    const ms = (b) => b.changedAt && !(b.monthDay > 0) && (b.days & ALL) === MONSAT;
    if ((d.blocks || []).some(ms)) {
      RB.Store.put("dossier", uid, { blocks: d.blocks.map((b) => (ms(b) ? Object.assign({}, b, { days: ALL, changedAt: Date.now() }) : b)), updatedAt: Date.now(), by: RB.uidOf() || "" }, true, true);
      RB.log("Dossier · " + nm + " · Mon–Sat tasks are now Daily").catch(() => {});
      return;
    }
    if (!legacy.length) return;
    const m = RB.member(uid) || {}, keep = (d.blocks || []).filter((b) => b.changedAt);
    RB.Store.put("dossier", uid, { blocks: keep, old: (d.old || []).concat(legacy.map((b) => Object.assign({}, b, { removedAt: Date.now() }))), viewers: viewers(uid), updatedAt: Date.now(), by: RB.uidOf() || "" }, true, true);
    RB.log("Dossier cleared on update day · " + RB.first(m.name) + " · " + legacy.length + " old tasks: " + legacy.map(say).join(" | ")).catch(() => {});
  };

  // ------------------------------------------------------------------ the page
  function page() {
    const ppl = RB.dosPeople();
    if (!ppl.length) return { html: '<div class="card"><div class="muted">Nobody has joined the team yet.</div></div>' };
    if (!ppl.some((m) => m.uid === S.dosSel)) S.dosSel = ppl[0].uid;
    const uid = S.dosSel, m = RB.member(uid), seat = RB.seatOfUid(uid) || {}, tt = RB.ttOf(seat), E = S.dosEdit && S.dosEdit.uid === uid ? S.dosEdit : null;
    const list = ppl.map((p) => { const n = blocks(p.uid).length, u = blocks(p.uid).filter((b) => unseen(p.uid, b)).length;
      return `<button class="tp-pl ${p.uid === uid ? "on" : ""}" data-dossel="${esc(p.uid)}"><span class="tp-av">${esc(RB.first(p.name)[0] || "?")}</span><span class="tp-name">${esc(RB.first(p.name))}</span><b class="${n ? "" : "low"}">${n || "none"}</b><span class="tp-rk dz-ns" ${u ? `title="${u} not seen on his phone yet"` : 'style="visibility:hidden"'}>●${u}</span></button>`; }).join("");
    const all = blocks(uid), K = S.dosKind && all.some((b) => kind(b) === S.dosKind) ? S.dosKind : "", bl = K ? all.filter((b) => kind(b) === K) : all, old = (doc(uid).old || []).concat(doc(uid).oldOwn || []).sort((a, b) => a.minute - b.minute);
    const seen = (b) => { const at = (doc(uid).seen || {})[b.id] || 0; return !b.changedAt ? "" : unseen(uid, b) ? '<span class="dz-st wait">● Not seen yet</span>' : `<span class="dz-st ok">✓ Seen ${esc(seenAt(at))}</span>`; };
    const row = (b) => `<div class="dz-row ${E && E.id === b.id ? "sel" : ""}"><span class="tm">${esc(range(b))}</span><span class="dz-rep"><span class="dz-kb k-${kind(b)}">${KN[kind(b)]}</span><small>${esc(daysLine(b))}</small></span><span class="ti"><b>${esc(b.title)}</b>${b.note ? `<small>${esc(b.note)}</small>` : ""}</span><span class="dz-ic">${icons(b)}</span><span>${seen(b)}</span><span class="dz-act"><button class="btnt" data-dosedit="${esc(b.id)}">Edit</button><button class="btnt dz-del" data-dosdel="${esc(b.id)}">Delete</button></span></div>`;
    const oldRow = (b) => `<div class="dz-orow"><span class="tm">${esc(range(b))}</span><span><b>${esc(b.title)}</b> <span class="sub">· ${esc(freq(b))}${b.byName ? " · added by " + esc(RB.first(b.byName)) : b.own ? " · made by himself" : ""}</span></span><button class="btnt" data-dosreadd="${esc(b.id)}">Re-add ›</button></div>`;
    const fchip = (k, l, n) => (n ? `<button class="dz-f ${K === k ? "on" : ""}" data-doskind="${k}" aria-pressed="${K === k}">${k ? `<i class="dz-dot k-${k}"></i>` : ""}${l} <b>${n}</b></button>` : "");
    const filters = all.length ? `<div class="dz-fl">${fchip("", "All", all.length)}${["daily", "weekly", "monthly"].map((k) => fchip(k, KN[k], all.filter((b) => kind(b) === k).length)).join("")}</div>` : "";
    const cal = calOn();
    const booked = all.reduce((s, b) => s + Math.max(0, b.endMinute - b.minute), 0);
    const html = `<div class="tp-person dz ${E ? "narrow" : ""}"><div class="card tp-plist tp-side"><div class="tp-hint" style="margin:0 4px 4px">Team · dossier tasks · <span class="dz-nsl">● not seen</span></div>${list}</div>
      <div class="card tp-main"><div class="dz-hd"><span class="tp-av big">${esc(RB.first(m.name)[0] || "?")}</span><div><h3>${esc(RB.first(m.name))}</h3><div class="sub">${esc(seat.designation || "")}${tt ? " · " + esc(RB.ttName(tt)) : " · no timetable yet (11 AM to 9 PM · Fri off until then)"}</div></div><div class="sp"></div><div class="seg tp-seg dzc-sw" role="group" aria-label="Show as"><button data-dzmode="0" class="${cal ? "" : "on"}" aria-pressed="${!cal}">☰ List</button><button data-dzmode="1" class="${cal ? "on" : ""}" aria-pressed="${cal}">▦ Calendar</button></div><button class="btnp" id="dosadd">+ Add dossier task</button></div>
      <div class="hint" style="margin-top:10px">${esc(RB.first(m.name))} sees and ticks these on his phone. Only the owner and people with “Set dossiers” can add, change or delete them. Every save reaches his phone right away, with a notification, and goes into the Change log.</div>
      ${cal ? calHtml(uid) : `${old.length ? `<div class="dz-old">📋 <span class="t"><b>${esc(RB.first(m.name))}'s old dossier</b> · ${old.length} task${old.length === 1 ? "" : "s"} deleted on update day, kept here so you can re-add the real ones</span><button class="btnt" id="dosold">${S.dosOld ? "Hide ▴" : "Show ▾"}</button></div>${S.dosOld ? `<div class="dz-olist">${old.map(oldRow).join("")}</div>` : ""}` : ""}
      ${filters}${bl.length ? `<div class="dz-colh"><span>TIME</span><span>REPEATS</span><span>DOSSIER TASK</span><span>EXTRAS</span><span>ON HIS PHONE</span><span></span></div>${bl.map(row).join("")}<div class="sub" style="margin-top:12px">${all.length} task${all.length === 1 ? "" : "s"} · sorted by time · ${Math.floor(booked / 60)} h ${booked % 60} min of his day booked</div>` : '<div class="muted" style="margin-top:14px">No dossier tasks yet. Press + Add dossier task.</div>'}`}</div></div>`;
    return { html, side: E ? panel(E) : "" };
  }

  // ------------------------------------------------------------------ add / edit panel (the draft lives in S.dosEdit, so a live redraw keeps it)
  // weekOf / skip / until (30 Nov calendar): the week "every N weeks" counts from, single days taken off, and the last day.
  // 30 Nov his card: "Also on his off day" starts OFF, so a new task skips his off day and company holidays.
  const draftOf = (uid, b) => b ? { uid, id: b.id, title: b.title, note: b.note || "", minute: b.minute, endMinute: b.endMinute, days: (b.days & ALL) === MONSAT ? ALL : b.days || ALL, monthDay: b.monthDay || 0, everyWeeks: b.everyWeeks || 1, onOffDay: !!b.onOffDay, remind: b.remindBefore > 0, remindBefore: b.remindBefore || 15, afterReview: !!b.afterReview, proof: !!b.proof, rep: b.monthDay > 0 ? "monthly" : (b.days & ALL) === ALL || (b.days & ALL) === MONSAT ? "daily" : "weekly",
      weekOf: b.weekOf || ((b.everyWeeks || 1) > 1 && b.changedAt ? isoOf(b.changedAt) : ""), skip: (b.skip || []).slice(), until: b.until || "" }
    : (() => { const g = gaps({ uid, id: "", days: ALL, monthDay: 0 })[0], s = g ? g[0] : ttOf(uid).start; return { uid, id: "", title: "", note: "", minute: s, endMinute: Math.min(s + 30, g ? g[1] : s + 30), days: ALL, monthDay: 0, everyWeeks: 1, onOffDay: false, remind: true, remindBefore: 15, afterReview: true, proof: false, rep: "daily", weekOf: "", skip: [], until: "" }; })();
  /** The draft as a block (the shape saved online and read by the phone's TeamBlock). */
  function blockOf(E) {
    const wk = E.rep === "weekly", b = { id: E.id || "_new", title: E.title.trim(), note: E.note.trim(), minute: E.minute, endMinute: E.endMinute, days: wk ? E.days & ALL : ALL, monthDay: E.rep === "monthly" ? E.monthDay : 0,
      everyWeeks: wk ? E.everyWeeks : 1, onOffDay: E.onOffDay, remindBefore: E.remind ? E.remindBefore : 0, proof: E.proof, afterReview: E.afterReview };
    if (wk && E.everyWeeks > 1) b.weekOf = E.weekOf || isoOf(E.day || Date.now());
    if ((E.skip || []).length) b.skip = E.skip.slice();
    if (E.until) b.until = E.until;
    return b;
  }
  /** Free stretches (30 min or more) inside his working hours on the days this task comes up. */
  function gaps(E) {
    const tt = ttOf(E.uid), busy = blocks(E.uid).filter((b) => b.id !== E.id && clashes(b, { days: E.days, monthDay: E.monthDay, minute: 0, endMinute: 1440 })).sort((a, b) => a.minute - b.minute);
    const out = []; let t = tt.start;
    busy.forEach((b) => { if (b.minute - t >= 30) out.push([t, Math.min(b.minute, tt.end)]); t = Math.max(t, b.endMinute); });
    if (tt.end - t >= 30) out.push([t, tt.end]);
    return out.filter((g) => g[1] - g[0] >= 30).slice(0, 4);
  }
  const chip = (on, attr, label) => `<button class="dz-chip ${on ? "on" : ""}" ${attr} aria-pressed="${on}">${label}</button>`;
  const sw = (k, on, title, sub) => `<label class="dz-sw"><span class="w"><b>${title}</b><small>${sub}</small></span><input type="checkbox" class="dz-tg" data-dossw="${k}" ${on ? "checked" : ""} aria-label="${esc(title.replace(/<[^>]+>/g, ""))}"></label>`;
  function panel(E) {
    const m = RB.member(E.uid) || {}, nm = esc(RB.first(m.name)), off = ttOf(E.uid).off || [], offN = off.map((d) => DAYN[(d + 6) % 7]).join(", ");
    const g = gaps(E), rb = E.remindBefore >= 60 ? E.remindBefore / 60 + " hour" : E.remindBefore + " min";
    return `<div class="ttpanel dzpanel"><h3>${E.id ? "Change dossier task" : "Add dossier task"} for ${nm}</h3><div class="sub">Goes to his phone as soon as you save</div>
      <div class="lbl">DOSSIER TASK</div><input id="dostitle" value="${esc(E.title)}" placeholder="e.g. Site photos to WhatsApp group" maxlength="80">
      <div class="lbl">NOTE (OPTIONAL)</div><input id="dosnote" value="${esc(E.note)}" placeholder="Anything he should know" maxlength="200">
      <div class="lbl">REPEATS</div><div class="dz-chips">${chip(E.rep === "daily", 'data-dosrep="daily"', "Daily")}${chip(E.rep === "weekly", 'data-dosrep="weekly"', "Weekly")}${chip(E.rep === "monthly", 'data-dosrep="monthly"', "Monthly")}</div>
      ${E.rep === "weekly" ? `<div class="ttdays">${[5, 6, 0, 1, 2, 3, 4].map((i) => `<button class="ttd ${E.days & (1 << i) ? "on" : ""}" data-dosday="${i}" aria-pressed="${!!(E.days & (1 << i))}">${DAYN[i]}</button>`).join("")}</div>
        <div class="lbl">EVERY</div><div class="dz-chips">${[1, 2, 3, 4].map((n) => chip(E.everyWeeks === n, `data-dosevery="${n}"`, n === 1 ? "Every week" : n + " weeks")).join("")}</div>` : ""}
      ${E.rep === "monthly" ? `<div class="dz-step"><button class="btnt" data-dosmd="-1" aria-label="Earlier day">−</button><b>On the ${ord(E.monthDay)}</b><button class="btnt" data-dosmd="1" aria-label="Later day">+</button></div><div class="sub">In shorter months it comes on the last day.</div>`
        : `<div class="sub">${esc(freq(E))}.${offN ? " " + offN + " is his weekly off day." : ""}</div>`}
      <div class="ttrow"><div><div class="lbl">START</div><input type="time" id="dosstart" value="${m2t(E.minute)}"></div><div><div class="lbl">END</div><input type="time" id="dosend" value="${m2t(E.endMinute)}"></div></div>
      <div class="sub">The Done notification comes at Start. His calendar keeps Start to End booked.</div>
      ${g.length ? `<div class="lbl">FREE TIMES IN HIS DAY</div><div class="dz-chips">${g.map((x) => `<button class="dz-chip dz-free" data-dosgap="${x[0]}-${x[1]}">${hm(x[0])} – ${hm(x[1])}</button>`).join("")}</div>` : ""}
      ${sw("onOffDay", E.onOffDay, "Also on his off day", E.onOffDay ? "Comes up on his off day too, when it's one of its days" : "Pauses on his weekly off day")}
      ${sw("remind", E.remind, "Remind him before", E.remind ? "An extra notification, " + rb + " before" : "Off")}
      ${E.remind ? `<div class="dz-chips" style="margin-left:4px">${[5, 15, 30, 60].map((n) => chip(E.remindBefore === n, `data-dosrem="${n}"`, n === 60 ? "1 hour" : n + " min")).join("")}</div>` : ""}
      ${sw("afterReview", E.afterReview, "📋 Tick after evening review", "Shows with today's numbers when the evening review ends")}
      ${sw("proof", E.proof, "📷 Photo proof on tick", "His tick opens the camera first. No photo, no tick.")}
      <div class="dz-note">On Save: ${nm} gets a notification and a card at the top of My tasks. Saved in the Change log.</div>
      <div class="err" id="doserr"></div>
      <div class="ttfoot"><div class="sp"></div><button class="link" id="doscancel">Cancel</button><button class="btnp" id="dossave">Save</button></div></div>`;
  }

  async function save(btn, force) {
    const E = S.dosEdit, err = (t) => { const e = document.getElementById("doserr"); if (e) e.textContent = t; };
    const title = E.title.trim();
    if (!title) return err("Write the dossier task first.");
    if (!(E.minute >= 0) || !(E.endMinute > E.minute)) return err("End must be after Start.");
    if (E.endMinute - E.minute < 10) return err("A dossier task is at least 10 minutes long.");
    if (E.rep === "weekly" && !(E.days & ALL)) return err("Pick at least one day.");
    const b = Object.assign(blockOf(E), { id: E.id || Math.random().toString(36).slice(2, 14) });
    const cur = blocks(E.uid), old = cur.find((x) => x.id === E.id);
    const same = old && ["title", "note", "minute", "endMinute", "days", "monthDay", "everyWeeks", "onOffDay", "remindBefore", "proof", "afterReview", "weekOf", "skip", "until"].every((k) => JSON.stringify(old[k] || "") === JSON.stringify(b[k] || ""));
    if (same) { S.dosEdit = null; return RB.render(); }
    // Point 1 (30 Nov): an overlap only warns; real work can have 2 or 3 tasks in one hour.
    const clash = cur.filter((x) => x.id !== b.id && clashes(x, b));
    if (clash.length && !force) return RB.confirm("Overlaps with " + clash.map((x) => "<b>" + esc(x.title) + "</b> (" + esc(range(x)) + ")").join(", ") + ". Save anyway?", "Save anyway", () => save(btn, true), false, "Change time");
    Object.assign(b, { by: (old && old.by) || RB.uidOf() || "", byName: (old && old.byName) || (D.me && D.me.name) || "Owner", changedAt: Date.now() });
    btn.disabled = true;
    const who = RB.first((RB.member(E.uid) || {}).name);
    S.dosEdit = null;
    await saveBlocks(E.uid, cur.filter((x) => x.id !== b.id).concat(b), old ? "Dossier · " + who + " · changed: " + say(old) + " → " + say(b) : "Dossier · " + who + " · added: " + say(b));
  }

  function bind(root, side) {
    root.querySelectorAll("[data-dossel]").forEach((e) => (e.onclick = () => { S.dosSel = e.dataset.dossel; S.dosEdit = null; S.dzScroll = null; S.dosOld = false; S.dosKind = ""; RB.render(); }));
    root.querySelectorAll("[data-doskind]").forEach((e) => (e.onclick = () => { S.dosKind = e.dataset.doskind; RB.render(); }));
    const uid = S.dosSel;
    root.querySelectorAll("[data-dzmode]").forEach((e) => (e.onclick = () => { S.dosCal = e.dataset.dzmode === "1"; ls("rb.dosCal", S.dosCal ? "1" : "0"); RB.render(); }));
    const cal = root.querySelector(".dzc"); if (cal) calBind(cal, uid);
    const add = root.querySelector("#dosadd"); if (add) add.onclick = () => { S.dosEdit = draftOf(uid); RB.render(); };
    const ob = root.querySelector("#dosold"); if (ob) ob.onclick = () => { S.dosOld = !S.dosOld; RB.render(); };
    root.querySelectorAll("[data-dosedit]").forEach((e) => (e.onclick = () => { const b = blocks(uid).find((x) => x.id === e.dataset.dosedit); if (b) { S.dosEdit = draftOf(uid, b); RB.render(); } }));
    root.querySelectorAll("[data-dosreadd]").forEach((e) => (e.onclick = () => {
      const d = doc(uid), b = (d.old || []).concat(d.oldOwn || []).find((x) => x.id === e.dataset.dosreadd); if (!b) return;
      S.dosEdit = Object.assign(draftOf(uid, b), { id: "" }); RB.render();
    }));
    root.querySelectorAll("[data-dosdel]").forEach((e) => (e.onclick = () => {
      const b = blocks(uid).find((x) => x.id === e.dataset.dosdel); if (!b) return;
      const who = RB.first((RB.member(uid) || {}).name);
      RB.confirm("Delete “" + esc(b.title) + "” (" + esc(range(b)) + ") from " + esc(who) + "'s dossier? It goes from his phone at once.", "Delete", async () => {
        if (S.dosEdit && S.dosEdit.id === b.id) S.dosEdit = null;
        await saveBlocks(uid, blocks(uid).filter((x) => x.id !== b.id), "Dossier · " + who + " · deleted: " + say(b));
      }, true);
    }));
    const E = S.dosEdit, P = side && side.querySelector(".dzpanel"); if (!E || !P) return;
    const redraw = () => RB.render();
    P.querySelector("#dostitle").oninput = (e) => (E.title = e.target.value);
    P.querySelector("#dosnote").oninput = (e) => (E.note = e.target.value);
    P.querySelector("#dosstart").onchange = (e) => { const v = t2m(e.target.value); if (v >= 0) { const len = E.endMinute - E.minute; E.minute = v; if (!(E.endMinute > v)) E.endMinute = Math.min(v + Math.max(len, 30), 1439); redraw(); } };
    P.querySelector("#dosend").onchange = (e) => { const v = t2m(e.target.value); if (v >= 0) { E.endMinute = v; redraw(); } };
    P.querySelectorAll("[data-dosrep]").forEach((b) => (b.onclick = () => {
      // The day clicked in the calendar (else today) is ticked for Weekly and is the date for Monthly.
      E.rep = b.dataset.dosrep;
      const t = E.day || Date.now();
      if (E.rep === "daily") E.days = ALL;
      else if (E.rep === "weekly" && (E.days & ALL) === ALL) E.days = dowBit(t);
      else if (E.rep === "monthly" && (E.day || !E.monthDay)) E.monthDay = new Date(t).getDate();
      redraw();
    }));
    P.querySelectorAll("[data-dosday]").forEach((b) => (b.onclick = () => { E.days ^= 1 << Number(b.dataset.dosday); redraw(); }));
    P.querySelectorAll("[data-dosevery]").forEach((b) => (b.onclick = () => { E.everyWeeks = Number(b.dataset.dosevery); redraw(); }));
    P.querySelectorAll("[data-dosmd]").forEach((b) => (b.onclick = () => { E.monthDay = Math.max(1, Math.min(31, E.monthDay + Number(b.dataset.dosmd))); redraw(); }));
    P.querySelectorAll("[data-dosrem]").forEach((b) => (b.onclick = () => { E.remindBefore = Number(b.dataset.dosrem); redraw(); }));
    P.querySelectorAll("[data-dossw]").forEach((c) => (c.onchange = () => { E[c.dataset.dossw] = c.checked; redraw(); }));
    P.querySelectorAll("[data-dosgap]").forEach((b) => (b.onclick = () => { const [a, z] = b.dataset.dosgap.split("-").map(Number), len = Math.max(30, E.endMinute - E.minute); E.minute = a; E.endMinute = Math.min(a + len, z); redraw(); }));
    P.querySelector("#doscancel").onclick = () => { S.dosEdit = null; redraw(); };
    const sv = P.querySelector("#dossave"); sv.onclick = () => save(sv);
  }

  // ------------------------------------------------------------------ Calendar (30 Nov, thread "Plan dossier calendar view")
  // List | Calendar switch; Day, Week, Month views (weeks Sat–Fri); click an empty hour to add; drag to move (Weekly: to
  // another day too; Monthly in Month view: to another date); drag the top or bottom edge to change the length (10-min
  // steps, at least 10 min). A drag only changes the open panel: Save sends it, one notification. Delete asks this day /
  // this day and after / all days. Week view colours only Weekly tasks, Month view only Monthly; Day view all.
  const DAY = 864e5, pad = (n) => String(n).padStart(2, "0");
  const sod = (t) => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
  const addD = (t, n) => { const d = new Date(t); d.setDate(d.getDate() + n); return d.getTime(); };
  const isoOf = (t) => { const d = new Date(t); return d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate()); };
  const fromIso = (s) => { const p = String(s).split("-").map(Number); return new Date(p[0], p[1] - 1, p[2]).getTime(); };
  const wkStart = (t) => addD(sod(t), -((new Date(t).getDay() + 1) % 7)); // Saturday, as RB.tp.weekStart and the phone
  const dowBit = (t) => 1 << ((new Date(t).getDay() + 6) % 7);
  const holOf = (t) => ((D.holidays && D.holidays.dates) || []).find((h) => h.d === isoOf(t));
  const isOffDay = (uid, t) => (ttOf(uid).off || []).includes(new Date(t).getDay());
  const ls = (k, v) => { try { if (v === undefined) return localStorage.getItem(k); localStorage.setItem(k, v); } catch (e) { /* private window: not remembered */ } return null; };
  const calOn = () => (S.dosCal === undefined ? (S.dosCal = ls("rb.dosCal") === "1") : S.dosCal);
  // Zoom (30 Nov): the day is always 0–24 h inside a 520 px box; px per hour runs from "whole day fits" to 140.
  // ⊟ Working hours fits his working hours in the box; ⇕ Full day fits all 24 hours (like the phone calendar's toggle).
  const BOX = 520, PXMIN = BOX / 24, PXMAX = 140;
  const pxh = () => { if (S.dzPx === undefined) { const z = Number(ls("rb.dosPx")); S.dzPx = z >= PXMIN && z <= PXMAX ? z : 0; } return S.dzPx || fitPx(S.dosSel); };
  const fitPx = (uid) => { const tt = ttOf(uid); return clamp(BOX / Math.max(1, (tt.end - tt.start) / 60), PXMIN, PXMAX); };
  const clamp = (v, a, z) => Math.max(a, Math.min(z, v));
  const dur = (n) => (n >= 60 ? Math.floor(n / 60) + " h" + (n % 60 ? " " + (n % 60) + " min" : "") : n + " min");
  const hl = (h) => (h % 12 || 12) + (h < 12 || h === 24 ? " AM" : " PM");
  const dname = (t, o) => new Date(t).toLocaleDateString("en-GB", o);

  /** Same rule as the phone (DossierTask.isOn): not on his off day or a company holiday unless "Also on his off day",
   * not on a skipped day or after "until"; Monthly on its date (the last day in shorter months); Weekly on its days,
   * every N weeks counted in Sat–Fri weeks from weekOf (else the week it was last set on the web). */
  function onDay(uid, b, t) {
    if (offFor(uid, b, t)) return false;
    return planned(uid, b, t) || !!movedFrom(uid, b, t);
  }
  const offFor = (uid, b, t) => !b.onOffDay && (isOffDay(uid, t) || holOf(t));
  /** 13 Dec (PHONE29) Monthly and every 2/3/4 weeks: a day that falls on his off day or a holiday moves to the next
   * working day (Fri 1 Jan → Sat 2 Jan). Daily and weekly still skip it. The day it moved from, or 0. Same as the phone's isOn. */
  function movedFrom(uid, b, t) {
    if (!(b.monthDay > 0 || (b.everyWeeks || 1) > 1)) return 0;
    for (let d = addD(t, -1), i = 0; i < 14 && offFor(uid, b, d); i++, d = addD(d, -1)) if (planned(uid, b, d)) return d;
    return 0;
  }
  RB.dosMoved = movedFrom;
  /** The plan alone, before off days and holidays. */
  function planned(uid, b, t) {
    const iso = isoOf(t), d = new Date(t);
    if (b.until && iso > b.until) return false;
    if ((b.skip || []).includes(iso)) return false;
    if (b.monthDay > 0) return d.getDate() === Math.min(b.monthDay, new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate());
    if (!(b.days & dowBit(t))) return false;
    const n = b.everyWeeks || 1; if (n <= 1) return true;
    const w = Math.round((wkStart(t) - wkStart(b.weekOf ? fromIso(b.weekOf) : b.changedAt || Date.now())) / (7 * DAY));
    return ((w % n) + n) % n === 0;
  }
  RB.dosOn = onDay;

  /** His saved tasks, with the open draft shown in their place (so panel changes show at once). */
  function calList(uid) {
    const E = S.dosEdit && S.dosEdit.uid === uid ? S.dosEdit : null, id = E && (E.id || "_new");
    const l = blocks(uid).filter((b) => b.id !== id);
    if (E) l.push(Object.assign(blockOf(E), { id, draft: true, changedAt: E.id ? (blocks(uid).find((b) => b.id === E.id) || {}).changedAt : 0 }));
    return l;
  }
  const shows = (uid, b, t) => onDay(uid, b, t) || (b.draft && S.dosEdit.day === t);
  /** Side by side when they overlap (as the Team Performance calendar). */
  function lay(items) {
    items.sort((a, b) => a.s - b.s || b.e - a.e);
    let cl = [], ce = -1;
    const flush = () => { const cols = []; cl.forEach((it) => { let c = cols.findIndex((end) => end <= it.s); if (c < 0) { c = cols.length; cols.push(0); } cols[c] = it.e; it.c = c; }); cl.forEach((it) => (it.n = cols.length)); cl = []; };
    items.forEach((it) => { if (cl.length && it.s >= ce) { flush(); ce = -1; } cl.push(it); ce = Math.max(ce, it.e); });
    if (cl.length) flush();
    return items;
  }
  const legend = (v) => `<div class="dzc-lg">${["daily", "weekly", "monthly"].map((k) => `<span><i class="q-${k}${(v === "week" && k !== "weekly") || (v === "month" && k !== "monthly") ? " q-grey" : ""}"></i>${KN[k]}</span>`).join("")}<span><i class="dzc-lo"></i>Off day</span><span><i class="dzc-lh"></i>Holiday</span></div>`;

  function calHtml(uid) {
    const v = S.dosCv || (S.dosCv = ls("rb.dosCv") || "week"), t0 = S.dosCd || (S.dosCd = sod(Date.now())), list = calList(uid);
    const a = wkStart(t0), label = v === "day" ? dname(t0, { weekday: "long", day: "numeric", month: "short", year: "numeric" })
      : v === "week" ? "Sat " + dname(a, { day: "numeric", month: "short" }) + " – Fri " + dname(addD(a, 6), { day: "numeric", month: "short", year: "numeric" }) : dname(t0, { month: "long", year: "numeric" });
    const px = pxh(), wh = Math.abs(px - fitPx(uid)) < 0.5, fd = Math.abs(px - PXMIN) < 0.5;
    const zoom = v === "month" ? "" : `<div class="seg tp-seg"><button data-dzfit="w" class="${wh ? "on" : ""}" aria-pressed="${wh}" title="His working hours fill the box">⊟ Working hours</button><button data-dzfit="f" class="${fd ? "on" : ""}" aria-pressed="${fd}" title="All 24 hours fit in the box">⇕ Full day</button></div>`
      + `<span class="dzc-zm" role="group" aria-label="Zoom"><button class="btnt" data-dzz="-1" aria-label="Zoom out" title="Zoom out (Ctrl + mouse wheel)" ${px <= PXMIN + 0.5 ? "disabled" : ""}>−</button><button class="btnt" data-dzz="1" aria-label="Zoom in" title="Zoom in (Ctrl + mouse wheel)" ${px >= PXMAX - 0.5 ? "disabled" : ""}>+</button></span>`;
    const top = `<div class="dzc-top"><div class="seg tp-seg">${["day", "week", "month"].map((k) => `<button data-dzcv="${k}" class="${v === k ? "on" : ""}" aria-pressed="${v === k}">${k[0].toUpperCase() + k.slice(1)}</button>`).join("")}</div>
      <button class="btnt" data-dzcn="-1" aria-label="Back">‹</button><b>${esc(label)}</b><button class="btnt" data-dzcn="1" aria-label="Next">›</button><button class="btnt" data-dzcn="0">Today</button>${zoom}<span class="sp"></span>${legend(v)}</div>`;
    const body = v === "month" ? month(uid, t0, list) : grid(uid, v === "day" ? [sod(t0)] : Array.from({ length: 7 }, (_, i) => addD(a, i)), list, v);
    return `<div class="dzc">${top}${body}</div>`;
  }

  function blockHtml(it, t, y, v) {
    const b = it.b, k = kind(b), top = y(it.s), h = Math.max(y(it.e) - top - 2, 14), grey = v === "week" && k !== "weekly" && !b.draft, one = h < 32;
    return `<div class="dzc-b q-${k}${grey ? " q-grey" : ""}${b.draft ? " dr" : ""}${one ? " one" : ""}${top < 48 ? " low" : ""}" data-dzb="${esc(b.id)}" data-dzt="${t}" tabindex="0" style="top:${top + 1}px;height:${h}px;left:calc(${(it.c / it.n) * 100}% + 1px);width:calc(${100 / it.n}% - 2px)" title="${esc(b.title || "New dossier task")} · ${esc(range(b))}">`
      + `<span class="dzc-tx">${esc(b.title || "New dossier task")}<small>${esc(range(b))}${v === "day" ? " · " + KN[k] : ""}</small></span><i class="dzc-h t" data-dzh="t"></i><i class="dzc-h b" data-dzh="b"></i>`
      + (b.draft ? "" : `<span class="dzc-hov"><button class="btnt" data-dzedit="${esc(b.id)}" data-dzt="${t}">✎ Edit</button><button class="btnt dz-del" data-dzdel="${esc(b.id)}" data-dzt="${t}">🗑 Delete</button></span>`) + `</div>`;
  }

  function grid(uid, days, list, v) {
    const tt = ttOf(uid), PX = pxh(), now = Date.now(), today = sod(now), a = 0, z = 24;
    const H = (z - a) * PX, y = (m) => ((m - a * 60) / 60) * PX;
    let lines = "";
    for (let h = a; h < z; h++) {
      lines += `<div class="tp-hr" style="top:${y(h * 60)}px;height:${PX}px"><span>${hl(h)}</span></div>`;
      if (PX >= 80) for (let q = 10; q < 60; q += 10) lines += `<div class="dzc-q" style="top:${y(h * 60 + q)}px"></div>`;
    }
    const bands = `<div class="dzc-out" style="top:0;height:${Math.max(0, y(tt.start))}px"></div><div class="dzc-out" style="top:${y(tt.end)}px;bottom:0"></div>`;
    const head = days.length > 1 ? `<div class="tp-whead"><span></span>${days.map((t) => {
      const n = list.filter((b) => onDay(uid, b, t)), hrs = Math.round(n.reduce((s, b) => s + b.endMinute - b.minute, 0) / 30) / 2, hol = holOf(t), off = isOffDay(uid, t);
      return `<button class="tp-wh${t === today ? " today" : ""}${hol || off ? " off" : ""}" data-dzgo="${t}" title="Open this day">${dname(t, { weekday: "short", day: "numeric" })}${t === today ? " · Today" : ""}<small>${hol ? "🏖 " + esc(hol.name || "Holiday") : off ? "Off day" : hrs + "h · " + n.length + " task" + (n.length === 1 ? "" : "s")}</small></button>`; }).join("")}</div>` : "";
    const cols = days.map((t) => {
      const hol = holOf(t), its = lay(list.filter((b) => shows(uid, b, t)).map((b) => ({ b, s: b.minute, e: Math.max(b.endMinute, b.minute + 10) })));
      const nowL = t === today && now - t < z * 3600000 && now - t > a * 3600000 ? `<div class="tp-now" style="left:0;top:${y((now - t) / 60000)}px"></div>` : "";
      return `<div class="tp-wc dzc-col${hol || isOffDay(uid, t) ? " off" : ""}${hol ? " hol" : ""}${t === today ? " today" : ""}" data-dzday="${t}">${bands}<div class="dzc-bl">${its.map((it) => blockHtml(it, t, y, v)).join("")}</div>${nowL}</div>`;
    }).join("");
    const hint = (v === "week" ? "Weekly tasks in colour, the rest greyed · click a day's name to open it · " : "") + "Click an empty spot to add · drag a task to move it · drag its top or bottom edge to change the length (10-min steps) · Ctrl + mouse wheel zooms";
    return `<div class="tp-week dzc-wk${days.length === 1 ? " one" : ""}">${head}<div class="dzc-box" id="dzcbox" style="height:${BOX}px"><div class="tp-wbody" style="height:${H}px" data-dza="${a}"><div class="tp-wgrid">${lines}</div><span></span>${cols}</div></div></div><div class="tp-hint" style="margin-top:6px">${hint}</div>`;
  }

  function month(uid, t0, list) {
    const d = new Date(t0), mth = d.getMonth(), first = new Date(d.getFullYear(), mth, 1).getTime(), start = wkStart(first), last = new Date(d.getFullYear(), mth + 1, 0).getTime(), today = sod(Date.now());
    const weeks = Math.round((wkStart(last) - start) / (7 * DAY)) + 1;
    let cells = "";
    for (let i = 0; i < weeks * 7; i++) {
      const t = addD(start, i), dd = new Date(t), hol = holOf(t), off = isOffDay(uid, t);
      const bl = list.filter((b) => shows(uid, b, t)).sort((x, y) => Number(kind(y) === "monthly" || !!y.draft) - Number(kind(x) === "monthly" || !!x.draft) || x.minute - y.minute);
      const pills = bl.slice(0, 3).map((b) => { const k = kind(b); return `<div class="dzc-p q-${k}${k !== "monthly" && !b.draft ? " q-grey" : ""}${b.draft ? " dr" : ""}" data-dzb="${esc(b.id)}" data-dzt="${t}" tabindex="0" title="${esc(b.title || "New dossier task")} · ${esc(range(b))} · ${KN[k]}"><span class="dzc-pt">${esc(hm(b.minute).replace(":00", ""))} ${esc(b.title || "New dossier task")}</span>`
        + (b.draft ? "" : `<span class="dzc-hov"><button class="btnt" data-dzedit="${esc(b.id)}" data-dzt="${t}">✎ Edit</button><button class="btnt dz-del" data-dzdel="${esc(b.id)}" data-dzt="${t}">🗑 Delete</button></span>`) + `</div>`; }).join("");
      cells += `<div class="dzc-mc${dd.getMonth() === mth ? "" : " x"}${off ? " off" : ""}${hol ? " hol" : ""}${t === today ? " today" : ""}" data-dzday="${t}"><div class="n"><b>${dd.getDate()}</b>${hol ? `<small>🏖 ${esc(hol.name || "Holiday")}</small>` : off ? "<small>Off day</small>" : ""}</div>${pills}${bl.length > 3 ? `<button class="dzc-more" data-dzgo="${t}">+${bl.length - 3} more</button>` : ""}</div>`;
    }
    const names = Array.from({ length: 7 }, (_, i) => `<span>${dname(addD(start, i), { weekday: "short" })}</span>`).join("");
    return `<div class="dzc-mo"><div class="dzc-mh">${names}</div><div class="dzc-mg">${cells}</div></div><div class="tp-hint" style="margin-top:6px">Monthly tasks in colour and listed first, the rest greyed · “+N more” opens that day · click a day to add a task on it · drag a Monthly task to another date to move it</div>`;
  }

  /** Open the panel for a task (the day clicked is kept for Weekly / Monthly). */
  function openEdit(uid, id, t) {
    if (S.dosEdit && S.dosEdit.uid === uid && (S.dosEdit.id || "_new") === id) { S.dosEdit.day = t; return; }
    const b = blocks(uid).find((x) => x.id === id); if (!b) return;
    S.dosEdit = Object.assign(draftOf(uid, b), { day: t }); RB.render();
  }
  /** Delete from the calendar: only this day (skip), this day and after (until the day before), or all days. */
  function delAsk(uid, id, t) {
    const b = blocks(uid).find((x) => x.id === id); if (!b) return;
    const who = RB.first((RB.member(uid) || {}).name), today = sod(Date.now()), past = t < today, cut = past ? today : t, day = (x) => dname(x, { weekday: "long", day: "numeric", month: "short" });
    const opts = [!past && ["one", "Only this day", day(t) + ". Every other day stays."], ["after", "This day and all after it", "Stops from " + day(cut) + ". The days before stay in his record."], ["all", "All days", "Deletes the whole task from his dossier."]].filter(Boolean);
    let pick = opts[0][0];
    const m = document.getElementById("modal");
    const draw = () => {
      m.innerHTML = `<div class="back"><div class="dlg dzc-dlg" role="dialog" aria-label="Delete dossier task"><h3>Delete “${esc(b.title)}”?</h3><div class="sub">${esc(KN[kind(b)])} · ${esc(daysLine(b))} · ${esc(range(b))}. It goes off ${esc(who)}'s phone right away.${past ? " Past days stay in his record." : ""}</div>
        ${opts.map((o) => `<button class="dzc-opt${pick === o[0] ? " on" : ""}" data-dzo="${o[0]}" role="radio" aria-checked="${pick === o[0]}"><i></i><span><b>${o[1]}</b><small>${esc(o[2])}</small></span></button>`).join("")}
        <div style="display:flex;justify-content:flex-end;gap:16px;margin-top:16px"><button class="link" id="cn">Cancel</button><button class="btnd" id="cy">Delete</button></div></div></div>`;
      m.querySelectorAll("[data-dzo]").forEach((e) => (e.onclick = () => { pick = e.dataset.dzo; draw(); }));
      m.querySelector("#cn").onclick = () => (m.innerHTML = "");
      m.querySelector("#cy").onclick = async () => {
        m.innerHTML = "";
        if (S.dosEdit && S.dosEdit.id === b.id) S.dosEdit = null;
        const rest = blocks(uid).filter((x) => x.id !== b.id), now = Date.now();
        if (pick === "all") return saveBlocks(uid, rest, "Dossier · " + who + " · deleted: " + say(b));
        if (pick === "one") return saveBlocks(uid, rest.concat(Object.assign({}, b, { skip: (b.skip || []).concat(isoOf(t)).filter((x, i, l) => l.indexOf(x) === i).sort(), changedAt: now })), "Dossier · " + who + " · taken off " + day(t) + " only: " + say(b));
        return saveBlocks(uid, rest.concat(Object.assign({}, b, { until: isoOf(addD(cut, -1)), changedAt: now })), "Dossier · " + who + " · stopped from " + day(cut) + ": " + say(b));
      };
    };
    draw();
  }

  let drag = null, wheelAt = 0;
  /** Zoom in or out a step, keeping the hour under the mouse (or the middle) where it is. */
  function zoom(dir, clientY) {
    const box = document.getElementById("dzcbox"), old = pxh(), z = clamp(dir > 0 ? old * 1.4 : old / 1.4, PXMIN, PXMAX); if (Math.abs(z - old) < 0.5) return;
    if (box) { const r = box.getBoundingClientRect(), off = clientY === undefined ? r.height / 2 : clientY - r.top, at = (box.scrollTop + off) / old; S.dzScroll = Math.max(0, at * z - off); }
    S.dzPx = z; ls("rb.dosPx", String(z)); RB.render();
  }
  /** ⊟ Working hours: his hours fill the box, scrolled to his start. ⇕ Full day: all 24 hours. */
  function fit(uid, full) {
    S.dzPx = full ? PXMIN : 0; ls("rb.dosPx", full ? String(PXMIN) : "0");
    S.dzScroll = full ? 0 : (ttOf(uid).start / 60) * fitPx(uid); RB.render();
  }
  function calBind(cal, uid) {
    cal.querySelectorAll("[data-dzcv]").forEach((e) => (e.onclick = () => { S.dosCv = e.dataset.dzcv; ls("rb.dosCv", S.dosCv); RB.render(); }));
    cal.querySelectorAll("[data-dzcn]").forEach((e) => (e.onclick = () => {
      const n = Number(e.dataset.dzcn), t = S.dosCd, d = new Date(t);
      S.dosCd = n === 0 ? sod(Date.now()) : S.dosCv === "day" ? addD(t, n) : S.dosCv === "week" ? addD(t, 7 * n) : new Date(d.getFullYear(), d.getMonth() + n, 1).getTime();
      RB.render();
    }));
    cal.querySelectorAll("[data-dzgo]").forEach((e) => (e.onclick = () => { S.dosCd = Number(e.dataset.dzgo); S.dosCv = "day"; RB.render(); }));
    cal.querySelectorAll("[data-dzfit]").forEach((e) => (e.onclick = () => fit(uid, e.dataset.dzfit === "f")));
    cal.querySelectorAll("[data-dzz]").forEach((e) => (e.onclick = () => zoom(Number(e.dataset.dzz))));
    cal.querySelectorAll("[data-dzedit]").forEach((e) => (e.onclick = () => openEdit(uid, e.dataset.dzedit, Number(e.dataset.dzt))));
    cal.querySelectorAll("[data-dzdel]").forEach((e) => (e.onclick = () => delAsk(uid, e.dataset.dzdel, Number(e.dataset.dzt))));
    cal.onkeydown = (ev) => { const b = ev.target.closest && ev.target.closest("[data-dzb]"); if (ev.key === "Enter" && b && ev.target === b) openEdit(uid, b.dataset.dzb, Number(b.dataset.dzt)); };
    const box = cal.querySelector("#dzcbox");
    if (box) {
      box.scrollTop = S.dzScroll != null ? S.dzScroll : (S.dzScroll = (ttOf(uid).start / 60) * pxh());
      box.onscroll = () => (S.dzScroll = box.scrollTop);
      box.addEventListener("wheel", (ev) => { if (!ev.ctrlKey) return; ev.preventDefault(); if (Date.now() - wheelAt < 150) return; wheelAt = Date.now(); zoom(ev.deltaY < 0 ? 1 : -1, ev.clientY); }, { passive: false });
    }
    cal.onpointerdown = (ev) => {
      if (ev.button !== 0 || ev.target.closest("button")) return;
      const col = ev.target.closest("[data-dzday]"); if (!col) return;
      const el = ev.target.closest("[data-dzb]"), b = el && calList(uid).find((x) => x.id === el.dataset.dzb);
      if (el && !b) return;
      const v = S.dosCv, body = cal.querySelector("[data-dza]");
      let mode = !el ? "new" : ev.target.dataset.dzh || "move";
      if (v === "month" && el && kind(b) !== "monthly") mode = "click";
      drag = { uid, el, b, mode, v, day: Number(col.dataset.dzday), to: Number(col.dataset.dzday), x: ev.clientX, y: ev.clientY, moved: false, s: b ? b.minute : 0, e: b ? b.endMinute : 0, a: body ? Number(body.dataset.dza) : 0, body };
      if (el) ev.preventDefault();
      try { cal.setPointerCapture(ev.pointerId); } catch (e) { /* old browser: moves still arrive */ }
    };
    cal.onpointermove = (ev) => {
      const d = drag; if (!d || !d.b || d.mode === "click") return;
      if (!d.moved && Math.abs(ev.clientY - d.y) + Math.abs(ev.clientX - d.x) < 5) return;
      if (!d.moved) { d.moved = true; RB.hold = true; d.el.classList.add("drag"); d.lab = d.el.appendChild(Object.assign(document.createElement("span"), { className: "dzc-lab" })); }
      const under = document.elementFromPoint(ev.clientX, ev.clientY);
      if (d.v === "month") {
        const cell = under && under.closest(".dzc-mc");
        if (cell && cell !== d.el.parentNode) { cell.insertBefore(d.el, cell.querySelector(".dzc-more")); d.to = Number(cell.dataset.dzday); }
        d.lab.textContent = "On the " + ord(new Date(d.to).getDate());
        return;
      }
      const PX = pxh(), dm = Math.round((((ev.clientY - d.y) / PX) * 60) / 10) * 10, b = d.b, len = b.endMinute - b.minute;
      if (d.mode === "move") { d.s = clamp(b.minute + dm, 0, 1440 - len); d.e = d.s + len; }
      else if (d.mode === "t") { d.s = clamp(b.minute + dm, 0, b.endMinute - 10); d.e = b.endMinute; }
      else { d.s = b.minute; d.e = clamp(b.endMinute + dm, b.minute + 10, 1440); }
      if (d.mode === "move" && d.v === "week" && kind(b) === "weekly") {
        const col = under && under.closest(".dzc-col");
        if (col && Number(col.dataset.dzday) !== d.to) { col.querySelector(".dzc-bl").appendChild(d.el); d.to = Number(col.dataset.dzday); }
      }
      const y = (m) => ((m - d.a * 60) / 60) * PX;
      d.el.style.top = y(d.s) + 1 + "px"; d.el.style.height = Math.max(y(d.e) - y(d.s) - 2, 14) + "px";
      d.lab.textContent = (d.v === "week" && kind(b) === "weekly" ? dname(d.to, { weekday: "short" }) + " · " : "") + hm(d.s) + " – " + hm(d.e) + " · " + dur(d.e - d.s);
      const E = S.dosEdit;
      if (E && E.uid === d.uid && (E.id || "_new") === b.id) { const st = document.getElementById("dosstart"), en = document.getElementById("dosend"); if (st) st.value = m2t(d.s); if (en) en.value = m2t(d.e); }
    };
    const end = (ev, cancel) => {
      const d = drag; drag = null; if (!d) return;
      RB.hold = false;
      if (cancel) return RB.render();
      if (!d.moved) {
        if (d.b) return openEdit(d.uid, d.b.id, d.day);
        if (d.mode !== "new") return;
        const E = Object.assign(draftOf(d.uid), { day: d.day });
        if (d.body) { const PX = pxh(), step = PX >= 80 ? 10 : 30, m = d.a * 60 + ((ev.clientY - d.body.getBoundingClientRect().top) / PX) * 60, s = clamp(Math.floor(m / step) * step, 0, 1430); E.minute = s; E.endMinute = Math.min(s + 30, 1440); }
        S.dosEdit = E; return RB.render();
      }
      const E = S.dosEdit && S.dosEdit.uid === d.uid && (S.dosEdit.id || "_new") === d.b.id ? S.dosEdit : draftOf(d.uid, blocks(d.uid).find((x) => x.id === d.b.id));
      E.day = d.to;
      if (d.v === "month") E.monthDay = new Date(d.to).getDate();
      else {
        E.minute = d.s; E.endMinute = d.e;
        // Weekly moved to another day: that day replaces the one it came from (Daily only moves in time).
        if (E.rep === "weekly" && d.to !== d.day && !(E.days & dowBit(d.to))) E.days = (E.days & ~dowBit(d.day)) | dowBit(d.to);
      }
      S.dosEdit = E; RB.render();
    };
    cal.onpointerup = (ev) => end(ev, false);
    cal.onpointercancel = (ev) => end(ev, true);
  }

  RB.dossierEd = { page, bind };
})();
