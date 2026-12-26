/* Team Performance numbers (locked 25 Nov, pending-list J1-J33). Built from zero, apart from the Meetings numbers in calc.js.
 *
 * Every task of a person comes in one shape: his own My tasks (own/{uid}/tasks), tasks given to him and plot file steps
 * (tasks), and his follow-ups (days/{uid}.fuAll, sent by the phone from v0.59).
 *  · First due date ("promise"): own tasks and follow-ups keep their first date; a given task's deadline only changes when
 *    the giver or a manager approves it, so its current deadline is the promise. Moving a date later never changes it.
 *  · On time % = on time ÷ (on time + late + overdue + not scheduled). Late with an outside reason counts nowhere.
 *  · Not scheduled = open with no date for more than the grace days. Moved N+ = tasks moved N or more times.
 *  · Dossier % = ticked ÷ due over the days (days/{uid}.dosDays). A day still open (today) never pulls it down.
 *  · Score = On time % × weight + Dossier % × weight; no dossier counts as 0, so nobody tops the list without one.
 *
 * 10 Dec (TP1-TP13, pending-list DG) Points instead of plain counts. Each counted task gets points: Done on time +10,
 * Late done by working days late (1 day +5, 2-3 +2, 4-7 0, 8+ -5), Overdue -5, No date (past the allowed days) -3, and
 * Moved many times -2 more. A task is on time when done by MIDNIGHT of its due day plus the office's "Extra days before
 * a task counts late" (working days; not plot steps, they keep their SOP timer). A type's % = its points ÷ (tasks × 10),
 * never below 0; the Tasks % mixes Assigned 40 · Follow-ups 40 · My tasks 20 (a type with no tasks gives its weight to
 * the others). A team task finished late with an OUTSIDE reason waits for the giver: Accepted = on time, Rejected =
 * late, not answered = counts nowhere. Dossier: done on its day +10; done in its Extra days to finish = the late
 * scale; Not done -5; a WHY reason the manager Accepted counts nowhere. Points and the extra days apply FROM THE DAY
 * THEY ARE CHANGED (perf.hist): older tasks keep the points of their time.
 */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, DAY = RB.DAY, GRACE = 60000;

  // ------------------------------------------------------------------ settings (config/meeting.perf)
  const DEF = {
    wOn: 50, wDos: 50, grace: 5, older: 5, movedN: 3, redBelow: 60, weakDay: 70, period: "week", weeks: 8,
    // [main screen, person report]; null = that place has no such part
    show: { oldOver: [true, true], oldUns: [null, true], moved: [null, true], needs: [false, null], trend: [true, true], dosBars: [true, true], byType: [null, true] },
    oldOverN: 3, needsN: 3, hidden: [],
    // 5 Dec (R1) "Show positions (1st, 2nd, 3rd)": off to start with; the score % always shows.
    ranks: false,
    // TP2/TP6 points and late-days scale; TP4 extra days before late; TP8 weights inside the Tasks half; DG4 Extra days to finish.
    // TP-OVERDUE (10 Dec) Overdue points by working days overdue: up to od1 = over, then up to od2 = o2, more = o3 (all -5 to start).
    pts: { on: 10, l1: 5, l2: 2, l3: 0, l4: -5, d1: 1, d2: 3, d3: 7, over: -5, od1: 7, od2: 14, o2: -5, o3: -5, nodate: -3, moved: -2 },
    allow: 0, wA: 40, wF: 40, wM: 20, extra: { w: 4, w2: 4, w34: 4, m: 5 }, hist: [],
  };
  function cfg() {
    const p = (D.cfg && D.cfg.perf) || {};
    const show = {}; Object.keys(DEF.show).forEach((k) => (show[k] = DEF.show[k].map((v, i) => (v === null ? null : p.show && p.show[k] && typeof p.show[k][i] === "boolean" ? p.show[k][i] : v))));
    return Object.assign({}, DEF, p, { show, hidden: Array.isArray(p.hidden) ? p.hidden : [], pts: Object.assign({}, DEF.pts, p.pts || {}),
      extra: Object.assign({}, DEF.extra, p.extra || {}), hist: Array.isArray(p.hist) ? p.hist : [] });
  }
  /** TP2 "from the day it is changed": the points and extra days in force at time t (each save adds a dated copy). */
  function cfgAt(t) {
    const c = cfg(), h = c.hist.filter((x) => x && x.at <= t).sort((x, y) => x.at - y.at).pop();
    if (h) return { pts: Object.assign({}, DEF.pts, h.pts || {}), allow: Number(h.allow) || 0 };
    // Before the first change: the values of the oldest saved copy's time were the defaults.
    return c.hist.length ? { pts: Object.assign({}, DEF.pts), allow: DEF.allow } : { pts: c.pts, allow: Number(c.allow) || 0 };
  }
  /** TP6 Late done points by working days late. */
  const latePts = (P, d) => (d <= P.d1 ? P.l1 : d <= P.d2 ? P.l2 : d <= P.d3 ? P.l3 : P.l4);
  /** TP-OVERDUE Overdue points by working days overdue. */
  const overPts = (P, d) => (d <= P.od1 ? P.over : d <= P.od2 ? P.o2 : P.o3);

  // ------------------------------------------------------------------ days and periods
  const sod = (t) => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
  const addDays = (t, n) => { const d = new Date(t); d.setDate(d.getDate() + n); return d.getTime(); };   // safe across clock changes
  /** RB's week starts on Saturday (locked). */
  const weekStart = (t) => { const d = sod(t); return addDays(d, -((new Date(d).getDay() + 1) % 7)); };
  const PERIODS = [["today", "Today"], ["week", "This week"], ["2w", "2 weeks"], ["month", "This month"]];
  function range(p, now) {
    const t = sod(now), ws = weekStart(now);
    if (p === "today") return [t, addDays(t, 1)];
    if (p === "2w") return [addDays(ws, -7), addDays(ws, 7)];
    if (p === "month") { const d = new Date(now); return [new Date(d.getFullYear(), d.getMonth(), 1).getTime(), new Date(d.getFullYear(), d.getMonth() + 1, 1).getTime()]; }
    return [ws, addDays(ws, 7)];
  }
  /** The same length of time just before, for the ▲▼ change on the cards. */
  function prevRange(p, now) {
    const [a, b] = range(p, now);
    if (p === "month") { const d = new Date(a); return [new Date(d.getFullYear(), d.getMonth() - 1, 1).getTime(), a]; }
    const n = Math.round((b - a) / DAY);
    return [addDays(a, -n), a];
  }
  const dayList = (a, b) => { const out = []; for (let t = a; t < b; t = addDays(t, 1)) out.push(t); return out; };
  const isoDay = (t) => { const d = new Date(t); return d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0"); };
  const parseDay = (s) => { const [y, m, d] = String(s).split("-").map(Number); return new Date(y, m - 1, d).getTime(); };

  /** A person's timetable (Team › Timetables): working minutes and week days off. Until one is set: 11 AM-9 PM, Friday off. */
  function tt(uid) {
    const s = RB.seatOfUid(uid), t = s && RB.ttOf ? RB.ttOf(s) : null;
    return { start: t ? t.start : 660, end: t ? t.end : 1260, off: t && Array.isArray(t.off) ? t.off : [5] };
  }
  const holidaySet = () => new Set(((D.holidays && D.holidays.dates) || []).map((h) => h.d));
  const isOff = (uid, t) => tt(uid).off.includes(new Date(t).getDay()) || holidaySet().has(isoDay(t));
  /** TP3/TP4 When a task turns late: midnight after its due day plus [allow] working days (plot steps: their exact time). */
  function deadline(uid, x, allow) {
    if (!x.promise) return 0;
    if (x.kind === "plot") return x.promise + GRACE;
    let d = sod(x.promise), n = allow;
    while (n > 0) { d = addDays(d, 1); if (!isOff(uid, d)) n--; }
    return addDays(d, 1);
  }
  /** Working days late: the working days from the day after the allowance up to the day it was done (at least 1). */
  function daysLate(uid, dl, doneAt) {
    let n = 0;
    for (let d = sod(dl); d <= sod(doneAt) && n < 400; d = addDays(d, 1)) if (!isOff(uid, d)) n++;
    return Math.max(1, n);
  }

  // ------------------------------------------------------------------ people
  /** Everyone this person may see (Access levels › Team Performance › how far), minus the ones hidden in Settings. */
  function people(withHidden) {
    const vis = RB.visibleSeats(), ids = new Set(vis.map((s) => s.uid)), hid = new Set(cfg().hidden);
    const only = RB.meet && RB.meet.tpOnly();   // 29 Nov N8: in a meeting's Team Performance step, only that meeting's people
    return D.members.filter((m) => m.status === "active" && ids.has(m.uid) && (withHidden || !hid.has(m.uid)) && (!only || only.has(m.uid)))
      .sort((a, b) => RB.first(a.name).localeCompare(RB.first(b.name)));
  }

  // ------------------------------------------------------------------ tasks in one shape
  const outsideNames = () => new Set(((RB.calc && RB.calc.reasonsCfg && RB.calc.reasonsCfg().outside) || []).map((x) => x.name));
  let memo = null;
  /** Every task of uid. Cached until the data changes (one render reads it many times). */
  function items(uid) {
    const key = [D.tasks, D.own[uid], D.days[uid]];
    if (memo && memo.uid === uid && memo.key.every((k, i) => k === key[i])) return memo.list;
    const out = [], out2 = outsideNames();
    const outside = (rs) => { const r = rs && rs.length ? rs[rs.length - 1] : null; return !!(r && (r.o || out2.has(r.r))); };
    // TP10 the giver's answer to the newest outside "why late" reason ("a" accepted, "r" rejected, "" not yet).
    const lastLate = (rs) => (rs || []).filter((r) => r && r.k === "late").sort((a, b) => (a.at || 0) - (b.at || 0)).pop();
    const outAns = (t) => { const r = lastLate(t.lateReasons); return r && r.o && t.outAns && t.outFor === r.at ? t.outAns : ""; };
    (D.own[uid] || []).forEach((t) => out.push({
      kind: "own", id: "o" + t.id, uid, raw: t, title: t.title || "", person: t.person || "", promise: t.firstDueAt || t.dueAt || 0, due: t.dueAt || 0,
      done: !!t.done, doneAt: t.doneAt || 0, moves: t.moves || 0, created: t.createdAt || 0, dur: t.durationMin || 30,
      // TP11 My tasks have no outside reasons: late is Late done always.
      reasons: t.reasons || [], outside: false, events: t.events || [],
    }));
    D.tasks.forEach((t) => {
      if (t.toUid !== uid || t.status === "cancelled" || t.status === "returned") return;
      const plot = !!t.plot;
      out.push({
        kind: plot ? "plot" : "given", id: "t" + t.id, taskId: t.id, raw: t, title: plot ? "Plot " + (t.plotNo || "") + " · " + (t.title || "") : t.title || "",
        // N7 A plot step waiting for the plot owner (27 Dec: or a material step waiting for goods) is never late meanwhile; "Plot owner came" moves its due by the duty hours waited.
        promise: (plot || t.mat) && t.waitAt && t.due ? t.due + Math.max(0, Date.now() - t.waitAt) : t.due || t.firstDue || 0, due: t.due || 0, done: t.status === "done" || t.status === "checked", doneAt: t.doneAt || 0, moves: 0,
        created: t.createdAt || 0, dur: 30, from: t.fromName || "", chain: t.passedTo ? [RB.first(t.fromName || ""), RB.first(t.toName || ""), t.passedTo] : null, urgent: !!t.urgent, stage: plot && t.step ? String(t.step).split(".")[0] : "",
        reasons: t.lateReasons || [], outside: !plot && outside(t.lateReasons), outAns: plot ? "" : outAns(t), events: t.events || [],
      });
    });
    const day = D.days[uid] || {};
    // The team task behind a follow-up (same title, he gave it or got it), newest open first: "Basharat → Husnain (→ Ilyas)".
    // N11 phones from 0.65.0 send the team task's id with each follow-up (a renamed task still matches); older phones by the same words.
    const taskOf = (f) => { if (f.team) { const t = D.tasks.find((x) => x.id === f.team && x.status !== "cancelled"); if (t || D.tasks.some((x) => x.id === f.team)) return t || null; }
      const k = (f.title || "").trim(); return k ? D.tasks.filter((t) => (t.title || "").trim() === k && (t.fromUid === uid || t.toUid === uid) && t.status !== "cancelled")
      .sort((a, b) => (b.status !== "done" && b.status !== "checked") - (a.status !== "done" && a.status !== "checked") || (b.createdAt || 0) - (a.createdAt || 0))[0] : null; };
    (day.fuAll || []).forEach((f) => { const t = taskOf(f), chain = t ? [RB.first(t.fromName || ""), RB.first(t.toName || "")].concat(t.passedTo ? [t.passedTo] : []) : null; out.push({
      kind: "fu", id: "f" + f.id, raw: f, chain, title: (f.title || "Call back") + (f.name && !chain ? " · " + f.name : ""), promise: f.first || f.due || 0, due: f.due || 0,
      done: !!f.done, doneAt: f.doneAt || 0, moves: (f.moves || []).length, created: f.created || 0, dur: 15, star: !!f.star,
      reasons: (f.moves || []).map((m) => ({ at: m.at, r: m.r })), outside: false, events: f.events || [],
    }); });
    memo = { uid, key, list: out };
    return out;
  }
  const KIND = { own: "My task", fu: "Follow-up", given: "Assigned", plot: "Plot file" };

  // ------------------------------------------------------------------ the facts
  /** How one task counts in [a, end) as things stood at T: { r: on | late | out | over | uns, pts, days, dl }, or null. */
  function judge(uid, x, a, end, T, c) {
    if (x.created > T) return null;
    const doneBy = x.done && x.doneAt <= T, at = cfgAt(x.promise || x.created), dl = deadline(uid, x, at.allow);
    let j = null;
    if (doneBy && x.promise >= a && x.promise < end) {
      if (x.doneAt <= dl || x.outAns === "a") j = { r: "on", pts: at.pts.on, acc: x.outAns === "a" };
      else if (x.outside && !x.outAns) j = { r: "out", pts: null };
      else { const d = daysLate(uid, dl, x.doneAt); j = { r: "late", days: d, pts: latePts(at.pts, d) }; }
    }
    if (!doneBy && x.promise > 0 && dl < T) { const d = daysLate(uid, dl, T); j = { r: "over", days: d, pts: overPts(at.pts, d) }; }
    if (!doneBy && !x.promise && x.created && x.created < T - c.grace * DAY) j = { r: "uns", pts: at.pts.nodate };
    if (j && j.pts != null && x.moves >= c.movedN) { j.moved = at.pts.moved; j.pts += at.pts.moved; }
    return j;
  }
  const groupOf = (x) => (x.kind === "fu" ? "F" : x.kind === "own" ? "M" : "A");

  /** Numbers for one person over [a, b), as things stood at T (now, or the end of a past week). */
  function facts(uid, a, b, T) {
    const c = cfg(), list = items(uid);
    const f = { onTime: 0, late: 0, lateOut: 0, overdue: 0, uns: 0, moved: 0, done: 0, kinds: {}, lateDays: 0 };
    const end = Math.min(b, T);
    const k = (x) => (f.kinds[x.kind] = f.kinds[x.kind] || { onTime: 0, late: 0, overdue: 0, uns: 0 });
    const G = { A: { p: 0, n: 0 }, F: { p: 0, n: 0 }, M: { p: 0, n: 0 } };
    list.forEach((x) => {
      if (x.created > T) return;
      const doneBy = x.done && x.doneAt <= T;
      if (doneBy && x.promise >= a && x.promise < end) f.done++;
      if (x.moves >= c.movedN && (!doneBy || (x.doneAt >= a && x.doneAt < b))) f.moved++;
      const j = judge(uid, x, a, end, T, c);
      if (!j) return;
      if (j.r === "on") { f.onTime++; k(x).onTime++; }
      else if (j.r === "out") f.lateOut++;
      else if (j.r === "late") { f.late++; k(x).late++; f.lateDays += j.days; }
      else if (j.r === "over") { f.overdue++; k(x).overdue++; }
      else { f.uns++; k(x).uns++; }
      if (j.pts == null) return;
      const g = G[groupOf(x)]; g.p += j.pts; g.n++;
    });
    const n = f.onTime + f.late + f.overdue + f.uns;
    f.counted = n;
    // TP8 Assigned 40 · Follow-ups 40 · My tasks 20; a type with nothing to count hands its weight to the others.
    const parts = [[G.A, c.wA], [G.F, c.wF], [G.M, c.wM]].filter(([g, w]) => g.n && Number(w) > 0);
    const wsum = parts.reduce((s2, [, w]) => s2 + Number(w), 0);
    f.on = wsum ? Math.round(parts.reduce((s2, [g, w]) => s2 + pct(g.p, g.n) * Number(w), 0) / wsum) : n ? pct(G.A.p + G.F.p + G.M.p, G.A.n + G.F.n + G.M.n) : null;
    f.groups = G;
    return f;
  }
  /** TP-PROOF Every counted task of uid in [a, b) with its result and points, by type, for the "How this % was made" window. */
  function explain(uid, a, b, T) {
    const c = cfg(), end = Math.min(b, T), rows = { A: [], F: [], M: [] };
    items(uid).forEach((x) => { const j = judge(uid, x, a, end, T, c); if (j) rows[groupOf(x)].push(Object.assign({ x }, j)); });
    Object.values(rows).forEach((l) => l.sort((p, q) => (p.x.promise || p.x.created) - (q.x.promise || q.x.created)));
    return rows;
  }
  /** Points as % of the best (tasks × 10), never below 0 and never above 100. */
  const pct = (p, n) => (n ? Math.max(0, Math.min(100, Math.round((p / (n * 10)) * 100))) : 0);
  /** TP1 How one task stands now, for the lists: on time, late (days late), overdue, open. */
  function state(uid, x, now) {
    const dl = deadline(uid, x, cfgAt(x.promise || x.created).allow);
    if (x.done) return x.doneAt <= dl || x.outAns === "a" ? { s: "on" } : x.outside && !x.outAns ? { s: "out" } : { s: "late", days: daysLate(uid, dl, x.doneAt) };
    return x.promise && dl < now ? { s: "over" } : { s: "open" };
  }

  /** Dossier days of uid in [a, b): [{ t, due, done, open, items }]; a day still open never counts against him. */
  function dosDays(uid, a, b, now) {
    const map = {};
    ((D.days[uid] || {}).dosDays || []).forEach((d) => (map[d.d] = d.i || []));
    return dayList(a, b).filter((t) => !isOff(uid, t) || (map[isoDay(t)] || []).length).map((t) => {
      const its = map[isoDay(t)];
      if (!its) return { t, due: 0, done: 0, open: t >= sod(now), items: [], none: true };
      // TP13 / DG-P4 Done on its day +10; done in its Extra days to finish: the late scale; Not done -5; a reason the
      // manager accepted counts nowhere; still open (today, or in its extra days) not yet.
      const P = cfgAt(t).pts, cnt = its.filter((i) => i.s === "D" || (i.s === "M" && i.x !== "a"));
      const pts = cnt.reduce((s2, i) => s2 + (i.s === "M" ? P.over : (Number(i.lt) || 0) > 0 ? latePts(P, Number(i.lt)) : P.on), 0);
      const done = its.filter((i) => i.s === "D").length, missed = cnt.length - done;
      return { t, due: done + missed, done, pts, all: its.length, open: its.some((i) => i.s === "O"), items: its, future: t > now };
    });
  }
  function dosPct(days) {
    const due = days.reduce((s2, d) => s2 + d.due, 0), done = days.reduce((s2, d) => s2 + d.done, 0), p = days.reduce((s2, d) => s2 + (d.pts || 0), 0);
    return { due, done, pct: due ? pct(p, due) : null };
  }
  const hasDossier = (uid) => ((D.days[uid] || {}).dosDays || []).length > 0;

  function score(on, dos) {
    const c = cfg(), w = (Number(c.wOn) || 0) + (Number(c.wDos) || 0);
    if (on == null && dos == null) return null;
    return w ? Math.round(((on || 0) * c.wOn + (dos || 0) * c.wDos) / w) : 0;
  }

  /** Everything the screens need for one person and one period. */
  function person(uid, p, now) {
    const [a, b] = range(p, now), f = facts(uid, a, b, now), days = dosDays(uid, a, b, now), d = dosPct(days);
    return { uid, f, days, dos: d.pct, dosDone: d.done, dosDue: d.due, score: score(f.on, d.pct) };
  }
  /** Weekly scores, oldest first (the 8-week line). */
  function trend(uid, now, weeks) {
    const out = [];
    for (let i = weeks - 1; i >= 0; i--) {
      const a = addDays(weekStart(now), -7 * i), b = addDays(a, 7), T = Math.min(b, now);
      const f = facts(uid, a, b, T), d = dosPct(dosDays(uid, a, b, T));
      out.push(score(f.on, d.pct));
    }
    return out;
  }
  /** All rows of a period, ranked by Score (rank always follows Score). Sort by [byRank] (no position last). */
  const byRank = (a, b) => (a.rank || 1e9) - (b.rank || 1e9) || RB.first(a.m.name).localeCompare(RB.first(b.m.name));
  function board(p, now) {
    const rows = people().map((m) => Object.assign({ m }, person(m.uid, p, now)));
    // 5 Dec (R2) Nothing done or due in the period (no score): no position. Equal scores share a position (1, 1, 3).
    const scored = rows.filter((r) => r.score != null).sort((x, y) => y.score - x.score || RB.first(x.m.name).localeCompare(RB.first(y.m.name)));
    scored.forEach((r, i) => (r.rank = i && r.score === scored[i - 1].score ? scored[i - 1].rank : i + 1));
    rows.forEach((r) => { if (r.score == null) r.rank = null; });
    return rows;
  }
  const avg = (arr) => { const v = arr.filter((x) => x != null); return v.length ? Math.round(v.reduce((s, x) => s + x, 0) / v.length) : null; };

  /** Indexes of the last [weeks] weeks in which the points or extra days were changed (marked on the score line). */
  function changedWeeks(now, weeks) {
    const out = [];
    for (let i = weeks - 1; i >= 0; i--) { const a = addDays(weekStart(now), -7 * i), b = addDays(a, 7); if (cfg().hist.some((h) => h && h.at >= a && h.at < b)) out.push(weeks - 1 - i); }
    return out;
  }

  RB.tp = { DEF, cfg, cfgAt, latePts, overPts, judge, explain, pct, deadline, daysLate, state, changedWeeks, sod, addDays, weekStart, PERIODS, range, prevRange, dayList, isoDay, parseDay, tt, isOff, people, items, KIND, facts, dosDays, dosPct, hasDossier, score, person, trend, board, byRank, avg, GRACE };
})();
