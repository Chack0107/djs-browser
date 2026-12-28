// Lado del navegador: da el conteo de rastreadores bloqueados y abre los flujos.
export class DJSInicioParent extends JSWindowActorParent {
  async receiveMessage({ name, data }) {
    const page = this.manager.documentURI?.specIgnoringRef;
    if (page !== Services.prefs.getStringPref("djs.newtab.url", "")) { return null; }

    if (name === "Datos") {
      const db = Cc["@mozilla.org/tracking-db-service;1"].getService(Ci.nsITrackingDBService);
      const now = Date.now();
      const [total, days] = await Promise.all([
        db.sumAllEvents(),
        db.getEventsByDateRange(now - 6 * 86400000, now),
      ]);
      return { total: Number(total) || 0, semana: days.reduce((n, d) => n + d.getResultByName("count"), 0), accesibilidad: Services.prefs.getBoolPref("djs.accesibilidad", false) };
    }

    if (name === "Paleta") {
      let p = null;
      try { p = JSON.parse(data.paleta); } catch (e) { return null; }
      const colors = p?.colores;
      const ok = colors && typeof colors === "object" ? Object.entries(colors).filter(([k, v]) => /^[a-z0-9-]{2,20}$/.test(k) && /^#[0-9a-f]{6}$/i.test(v)).slice(0, 20) : [];
      const text = ok.length ? JSON.stringify(Object.fromEntries(ok)) : "";
      Services.prefs.setBoolPref("djs.paleta.soloInicio", p?.solo === true);
      if (Services.prefs.getStringPref("djs.paleta", "") !== text) { Services.prefs.setStringPref("djs.paleta", text); }
      return null;
    }

    if (name === "Accesibilidad") {
      Services.prefs.setBoolPref("djs.accesibilidad", data.valor === true);
      return null;
    }

    if (name === "Abrir") {
      const gBrowser = this.browsingContext.topChromeWindow?.gBrowser;
      if (!gBrowser || !Array.isArray(data.urls)) { return null; }
      const urls = data.urls.slice(0, 10).filter((u) => typeof u === "string" && /^https?:\/\//i.test(u) && URL.canParse(u));
      const tabs = urls.map((u) => gBrowser.addWebTab(u, { inBackground: true }));
      if (tabs[0]) { gBrowser.selectedTab = tabs[0]; }
    }
    return null;
  }
}
