// Puente entre newtab/perfiles.html y el navegador. Solo se registra para esa URL.
export class DJSPerfilesChild extends JSWindowActorChild {
  async handleEvent(event) {
    let q;
    try { q = JSON.parse(String(event.detail)); } catch (e) { return; }
    const r = await this.sendQuery("Pedir", { accion: String(q.accion), datos: q.datos }).catch(() => ({ error: "No hubo respuesta del navegador." }));
    const win = this.contentWindow;
    if (win) { win.dispatchEvent(new win.CustomEvent("DJSPerfiles:Respuesta", { detail: JSON.stringify({ n: q.n, r }) })); }
  }
}
