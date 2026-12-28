// Lado del navegador: pasa cada petición a config/djs.cfg, que es quien maneja los perfiles.
export class DJSPerfilesParent extends JSWindowActorParent {
  async receiveMessage({ name, data }) {
    const home = Services.prefs.getStringPref("djs.newtab.url", "");
    const page = this.manager.documentURI?.specIgnoringRef;
    if (name !== "Pedir" || !home || page !== home.replace(/index\.html$/, "perfiles.html")) { return null; }
    const req = { accion: data.accion, datos: data.datos || {}, win: this.browsingContext.topChromeWindow, respuesta: null };
    Services.obs.notifyObservers({ wrappedJSObject: req }, "djs-perfiles");
    return req.respuesta;
  }
}
