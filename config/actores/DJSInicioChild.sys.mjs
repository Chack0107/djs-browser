// Puente entre newtab/index.html y el navegador. Solo se registra para esa URL.
export class DJSInicioChild extends JSWindowActorChild {
  receiveMessage({ name, data }) {
    const win = this.contentWindow;
    if (name === "Activa" && win) { win.dispatchEvent(new win.CustomEvent("DJSInicio:Activa", { detail: data.valor === true })); }
  }
  async handleEvent(event) {
    if (event.type === "DJSInicio:Pedir") {
      const datos = await this.sendQuery("Datos").catch(() => null);
      const win = this.contentWindow;
      if (win && datos) {
        win.dispatchEvent(new win.CustomEvent("DJSInicio:Datos", { detail: Cu.cloneInto(datos, win) }));
      }
    } else if (event.type === "DJSInicio:Paleta") {
      this.sendAsyncMessage("Paleta", { paleta: String(event.detail).slice(0, 2000) });
    } else if (event.type === "DJSInicio:Accesibilidad") {
      this.sendAsyncMessage("Accesibilidad", { valor: event.detail === true });
    } else if (event.type === "DJSInicio:Abrir") {
      let urls;
      try { urls = JSON.parse(String(event.detail)); } catch (e) { return; }
      this.sendAsyncMessage("Abrir", { urls });
    }
  }
}
