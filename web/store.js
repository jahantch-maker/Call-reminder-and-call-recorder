/* Settings › Store items (27 Dec): the material list of the phone's "New demand" shop. Owner only.
 * config/store { houses [names], depts [{ id, n, ur, c, pic, secs [{ id, n, ur, pic, items [{ id, n, ur, u, s [sizes], site, pic }] }] }] }
 * and storePics/{id} { b } for pictures added here. Until the first change, storeitems/default.json is what the phones show. */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, S = RB.S, esc = RB.esc;
  const COLOURS = ["#f3ead9", "#dff3e4", "#fde4e4", "#dfeafc", "#f1e9dc", "#e6e9f0"];
  let def = null, asked = false;
  const pics = {}; // pictures added here, by id: a data address, or null while it is read
  const now = () => D.store || def;
  const copy = () => JSON.parse(JSON.stringify(now()));
  const save = (m, note) => { RB.Store.saveConfig("store", m); D.store = m; RB.log("Store items: " + note); RB.stSaved(); };

  function src(k) {
    if (!k) return "";
    if (!k.startsWith("c_")) return "storeitems/" + encodeURIComponent(k) + ".webp";
    if (pics[k] === undefined && !RB.DEMO) {
      pics[k] = null;
      RB.tref().collection("storePics").doc(k).get().then((d) => { if (d.exists) { pics[k] = "data:image/jpeg;base64," + d.data().b.toBase64(); RB.soft(); } }).catch(() => { delete pics[k]; });
    }
    return pics[k] || "";
  }
  const pic = (at, k, name) => { const u = src(k); return `<button class="sto-p" data-stopic="${at}" aria-label="Change the picture of ${esc(name)}" title="Change picture">${u ? `<img src="${u}" alt="" loading="lazy">` : "＋"}</button>`; };
  const box = (at, f, v, label, extra) => `<input data-stoset="${at}:${f}" value="${esc(v || "")}" placeholder="${label}" aria-label="${label}" ${extra || ""}>`;
  const ur = 'dir="rtl" lang="ur" class="sto-ur"';

  RB.storeHtml = () => {
    if (!now()) {
      if (!asked) { asked = true; fetch("storeitems/default.json").then((r) => r.json()).then((j) => { def = j; RB.render(); }).catch(() => { asked = false; RB.toast("Couldn't read the list. Check the internet and open this page again."); }); }
      return '<div class="card st-card"><div class="muted">Loading…</div></div>';
    }
    const m = now(), d = m.depts.find((x) => x.id === S.stoDept) || m.depts[0], di = m.depts.indexOf(d);
    const houses = `<div class="card st-card"><h4 class="st-h">Houses · <span>${m.houses.length}</span>${RB.stInfo("The houses a contractor can pick for his demand. Type the name the way he knows it and press Add. Example: House 19A. Removing a house only takes it off the list; demands already sent keep it.")}</h4>
      <div class="sto-hs">${m.houses.map((h, i) => `<span class="sto-h">${esc(h)}<button data-stohdel="${i}" aria-label="Remove ${esc(h)}">×</button></span>`).join("") || '<span class="muted">No houses yet. Add at least one, or no demand can be sent.</span>'}</div>
      <div class="sto-add"><input id="stohn" maxlength="40" placeholder="House name, e.g. House 19A" aria-label="House name"><button class="btnp" id="stohadd">Add</button></div></div>`;
    const tabs = m.depts.map((x) => `<button class="dz-chip ${x === d ? "on" : ""}" data-stodept="${esc(x.id)}">${esc(x.n)}</button>`).join("");
    const secs = !d ? "" : d.secs.map((s, si) => `<div class="sto-s"><div class="sto-sh">${pic(di + "." + si, s.pic, s.n)}${box(di + "." + si, "n", s.n, "Section name", 'maxlength="40"')}${box(di + "." + si, "ur", s.ur, "اردو نام", ur)}<button class="btnt" data-stodel="${di}.${si}">Remove section</button></div>
      <div class="sto-r sto-top"><span></span><span>Item${RB.stInfo("The name in English. Start it with the section's name if you like: inside the PPRC section “PPRC elbow” shows as just “Elbow”, and in Search as “PPRC elbow”.")}</span><span>Urdu name</span><span>Unit${RB.stInfo("What it is counted in. It shows next to the number. Examples: bags, trolleys, pieces, kg, lengths.")}</span><span>Sizes${RB.stInfo("Put a comma between sizes. Each one becomes its own row with − and + on the phone. Empty = no sizes. Example: 20 mm, 25 mm, 32 mm.")}</span><span>To site${RB.stInfo("On: the goods go straight to the contractor's site. Off: he collects them from the store. The contractor sees “to your site” or “from store” in his cart. Example: sand, cement and bricks On; elbows Off.")}</span><span></span></div>
      ${s.items.map((i, ii) => { const at = `${di}.${si}.${ii}`; return `<div class="sto-r">${pic(at, i.pic, i.n)}${box(at, "n", i.n, "Item name", 'maxlength="60"')}${box(at, "ur", i.ur, "اردو نام", ur)}${box(at, "u", i.u, "Unit", 'maxlength="14"')}${box(at, "s", (i.s || []).join(", "), "No sizes")}<button class="sw ${i.site ? "on" : ""}" role="switch" aria-checked="${!!i.site}" aria-label="${esc(i.n)} goes to site" data-stosite="${at}"></button><button class="btnt" data-stodel="${at}" aria-label="Remove ${esc(i.n)}">Remove</button></div>`; }).join("")}
      <button class="btnt" data-stonew="${di}.${si}">＋ Add item</button></div>`).join("");
    return `${houses}<div class="card st-card"><h4 class="st-h">Items · <span>${m.depts.reduce((n, x) => n + x.secs.reduce((k, s) => k + s.items.length, 0), 0)}</span>${RB.stInfo("The material a contractor sees in “New demand” on his phone: departments, then sections, then items. Click a picture to change it. Every change is saved at once and reaches the phones in a few seconds. Removing an item never changes demands already sent. A section with no item does not show on the phone.")}</h4>
      <div class="sto-t">${tabs}<button class="dz-chip" id="stodnew">＋ Department</button></div>
      ${d ? `<div class="sto-sh sto-d">${pic(String(di), d.pic, d.n)}${box(String(di), "n", d.n, "Department name", 'maxlength="30"')}${box(String(di), "ur", d.ur, "اردو نام", ur)}<button class="btnt" data-stodel="${di}">Remove department</button></div>${secs}<button class="btnt" data-stonew="${di}">＋ Add section</button>` : ""}<div class="foot"><a href="storeitems/credits.txt" target="_blank" rel="noopener">Where the pictures come from</a></div></div>`;
  };

  /** "0.2.1" = department 0, section 2, item 1: the row itself and the list it is in. */
  const find = (m, at) => { const p = at.split(".").map(Number); let list = m.depts, x = list[p[0]]; if (p.length > 1) { list = x.secs; x = list[p[1]]; } if (p.length > 2) { list = x.items; x = list[p[2]]; } return { x, list, i: p[p.length - 1], what: ["department", "section", "item"][p.length - 1] }; };

  RB.storeBind = (root) => {
    const all = (q, fn) => root.querySelectorAll(q).forEach(fn), one = (q) => root.querySelector(q);
    if (!now()) return;
    all("[data-stodept]", (b) => (b.onclick = () => { S.stoDept = b.dataset.stodept; RB.render(); }));
    const addHouse = () => {
      const v = one("#stohn").value.trim().replace(/\s+/g, " "), m = copy(); if (!v) return one("#stohn").focus();
      if (m.houses.some((h) => h.toLowerCase() === v.toLowerCase())) return RB.toast(v + " is already in the list");
      m.houses.push(v); m.houses.sort((a, b) => a.localeCompare(b, "en", { numeric: true }));
      save(m, "house " + v + " added"); RB.render(); const n = document.getElementById("stohn"); if (n) n.focus();
    };
    one("#stohadd").onclick = addHouse;
    one("#stohn").onkeydown = (e) => { if (e.key === "Enter") addHouse(); };
    all("[data-stohdel]", (b) => (b.onclick = () => { const m = copy(), h = m.houses.splice(Number(b.dataset.stohdel), 1)[0]; save(m, "house " + h + " removed"); RB.render(); }));
    all("[data-stoset]", (i) => (i.onchange = () => {
      const [at, f] = i.dataset.stoset.split(":"), m = copy(), r = find(m, at), v = i.value.trim();
      if (f === "n" && !v) { i.value = r.x.n; return RB.toast("A name is needed"); }
      if (f === "u" && !v) { i.value = r.x.u; return RB.toast("A unit is needed, e.g. pieces"); }
      r.x[f] = f === "s" ? Array.from(new Set(v.split(/[,،]/).map((z) => z.trim()).filter(Boolean))) : v;
      save(m, r.x.n + " changed");
    }));
    all("[data-stosite]", (b) => (b.onclick = () => { const m = copy(), r = find(m, b.dataset.stosite); r.x.site = !r.x.site; b.classList.toggle("on", r.x.site); b.setAttribute("aria-checked", r.x.site); save(m, r.x.n + (r.x.site ? " goes to the site" : " comes from the store")); }));
    all("[data-stodel]", (b) => (b.onclick = () => {
      const at = b.dataset.stodel, r0 = find(now(), at);
      RB.confirm(`Remove the ${r0.what} “${esc(r0.x.n)}”${r0.what === "item" ? "" : " and everything in it"}? It goes from the phones too.`, "Remove", () => {
        const m = copy(), r = find(m, at); if (!r.x || r.x.id !== r0.x.id) return RB.render();
        r.list.splice(r.i, 1); save(m, r0.what + " " + r0.x.n + " removed"); RB.render();
      }, true);
    }));
    const fresh = (at) => { RB.render(); const n = document.querySelector(`[data-stoset="${at}:n"]`); if (n) { n.focus(); n.select(); } };
    all("[data-stonew]", (b) => (b.onclick = () => {
      const at = b.dataset.stonew, m = copy(), r = find(m, at), item = at.includes("."), list = item ? r.x.items : r.x.secs;
      list.push(item ? { id: RB.id(), n: "New item", ur: "", u: "pieces", s: [], site: false, pic: "" } : { id: RB.id(), n: "New section", ur: "", pic: "", items: [] });
      save(m, (item ? "item" : "section") + " added to " + r.x.n); fresh(at + "." + (list.length - 1));
    }));
    one("#stodnew").onclick = () => { const m = copy(), id = RB.id(); m.depts.push({ id, n: "New department", ur: "", c: COLOURS[m.depts.length % COLOURS.length], pic: "", secs: [] }); S.stoDept = id; save(m, "department added"); fresh(String(m.depts.length - 1)); };
    all("[data-stopic]", (b) => (b.onclick = () => {
      const f = document.createElement("input"); f.type = "file"; f.accept = "image/*";
      f.onchange = async () => {
        if (!f.files[0]) return;
        const id0 = find(now(), b.dataset.stopic).x.id;
        try {
          const j = await RB.shrink(f.files[0], 480), id = "c_" + RB.id();
          if (!RB.DEMO) await RB.tref().collection("storePics").doc(id).set({ b: firebase.firestore.Blob.fromBase64String(j) });
          pics[id] = "data:image/jpeg;base64," + j;
          const m = copy(), r = find(m, b.dataset.stopic); if (!r.x || r.x.id !== id0) return RB.render();
          r.x.pic = id; save(m, "picture of " + r.x.n + " changed"); RB.render();
        } catch (e) { RB.alertBox("Couldn't save the picture: " + esc(e.message || e)); }
      };
      f.click();
    }));
  };
})();
