"use strict";
// Une newtab/index.html con la app de Android. Va antes que el código de la página para no perder sus avisos.
(() => {
  const $ = (id) => document.getElementById(id);
  const puerto = browser.runtime.connectNative("djs");
  const di = (tipo, datos) => puerto.postMessage({ tipo, ...datos });
  const avisa = (tipo, detail) => dispatchEvent(new CustomEvent("DJSInicio:" + tipo, { detail }));

  addEventListener("DJSInicio:Paleta", (ev) => di("paleta", { paleta: String(ev.detail) }));
  addEventListener("DJSInicio:Pedir", () => di("datos"));
  addEventListener("DJSInicio:Abrir", (ev) => di("abrir", { urls: JSON.parse(ev.detail) }));

  const pedidas = new Map();
  globalThis.djsMiniatura = (f) => new Promise((ok) => { pedidas.set(f.name, ok); di("miniatura", { nombre: f.name }); setTimeout(ok, 15000, ""); });
  const poner = (id, v) => { $(id).value = v; $(id).dispatchEvent(new Event("input", { bubbles: true })); };
  puerto.onMessage.addListener((m) => {
    if (m.tipo === "datos") avisa("Datos", { total: m.total, semana: m.semana });
    else if (m.tipo === "activa") avisa("Activa", m.valor);
    else if (m.tipo === "miniatura") { pedidas.get(m.nombre)?.(m.jpg && "data:image/jpeg;base64," + m.jpg); pedidas.delete(m.nombre); }
    else if (m.tipo === "atras") atras();
    else if (m.tipo === "boton") {
      if (m.cual === "inclinar") document.body.classList.toggle("tilting");
      else $({ widgets: "bar-w", deshacer: "o-undo", listo: "bar-ok" }[m.cual])?.click();
    }
    else if (m.tipo === "teclado") { teclado = m.alto; subir(); }
    else if (m.tipo === "acceso") {
      if ($("o-tile").disabled) return di("aviso", { texto: "El inicio ya tiene 12 accesos. Quita uno para añadir otro." });
      $("o-tile").click();
      poner("f-name", m.nombre.slice(0, 32)); poner("f-url", m.url);
      $("dlg-form").requestSubmit();
      di("aviso", { texto: $("dlg").open ? "No se pudo añadir esa página" : "Añadida al inicio" });
      if ($("dlg").open) $("dlg").close();
    } else if (m.tipo === "migrar") { // lo que ya tenías en la primera versión de la app
      try {
        if (m.accesos) localStorage.setItem("djs.tiles", JSON.stringify(JSON.parse(m.accesos).map(([url, name]) => {
          const icon = ["youtube.com", "github.com", "notion.so", "drive.google.com", "netflix.com"].find((h) => new URL(url).host.endsWith(h));
          return { name, url: url.replace("//m.youtube.com", "//www.youtube.com"), ...(icon && { icon: icon.split(".")[0] }) };
        })));
        if (m.frase) localStorage.setItem("djs.inicio", JSON.stringify({ ...JSON.parse(localStorage.getItem("djs.inicio") || "{}"), phrase: m.frase.slice(0, 60) }));
        di("migrado");
      } finally { setTimeout(() => location.reload(), 60); }
    } else if (m.tipo === "fondo") {
      const b = Uint8Array.from(atob(m.jpg), (c) => c.charCodeAt(0)), d = new DataTransfer();
      d.items.add(new File([b], "Tu fondo.jpg", { type: "image/jpeg" }));
      $("bg-file").files = d.files;
      $("bg-file").dispatchEvent(new Event("change"));
      // addOwn guarda en segundo plano: se confirma cuando aparece en la galería.
      const mirar = setInterval(() => { if (JSON.parse(localStorage.getItem("djs.fondos") || "[]").length) { clearInterval(mirar); di("fondoListo"); } }, 500);
      setTimeout(() => clearInterval(mirar), 20000);
    }
  });

  /* Teclado: la página no cambia de tamaño (se moverían los widgets); sube lo justo. */
  let teclado = 0;
  function subir() {
    document.documentElement.style.setProperty("--teclado", teclado + "px");
    const el = document.activeElement, campo = el?.matches("input, textarea") && !el.closest("dialog");
    document.body.style.transform = "";
    if (!teclado || !campo) return;
    const falta = el.getBoundingClientRect().bottom + 14 - (innerHeight - teclado);
    if (falta > 0) document.body.style.transform = `translateY(${-Math.round(falta)}px)`;
  }
  document.addEventListener("focusin", () => { if (teclado) subir(); });

  /* Atrás cierra lo que esté abierto. */
  const abierto = () => !!document.querySelector("dialog[open], .menu.open") || document.body.matches(".editing, .panelled");
  function atras() {
    const d = document.querySelector("dialog[open]");
    if (d) return d.close();
    if (document.body.matches(".editing.panelled")) return $("o-move").click(); // primero baja la hoja
    document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
  }
  // Mientras editas, los botones de edición ocupan el lugar de la barra de la app y así no tapan ningún widget.
  let antes = "";
  const mira = new MutationObserver(() => {
    const c = document.body.classList, e = { abierto: abierto(), editando: c.contains("editing"), hoja: c.contains("panelled"), deshacer: !$("o-undo").hidden, inclinar: c.contains("tilting") }, s = JSON.stringify(e);
    if (s !== antes) { antes = s; di("estado", e); }
  });
  mira.observe($("o-undo"), { attributes: true, attributeFilter: ["hidden"] });
  mira.observe(document.body, { attributes: true, attributeFilter: ["class"] });
  document.querySelectorAll("dialog").forEach((d) => mira.observe(d, { attributes: true, attributeFilter: ["open"] }));

  /* El buscador usa el de la app, con tu historial y favoritos. */
  const q = $("q");
  q.readOnly = true;
  q.inputMode = "none";
  $("search").addEventListener("click", (ev) => { ev.preventDefault(); ev.stopPropagation(); q.blur(); di("buscar"); }, true);
  $("search").querySelector(".go").type = "button";

  /* Dejar presionado: un acceso se edita; el fondo abre el editor. */
  addEventListener("contextmenu", (ev) => {
    if (ev.target.closest("input, textarea")) return;
    ev.preventDefault();
    if (document.body.matches(".editing, .panelled") || ev.target.closest("dialog")) return;
    const t = ev.target.closest("a.tile");
    if (t) t.querySelector(".tile-actions button").click();
    else if (!ev.target.closest("button, .card, .search")) $("custom").click();
  });

  for (const id of ["bar-ok", "panel-x"]) $(id).addEventListener("click", () => document.body.classList.remove("tilting"));

  $("pal-where").querySelector('[data-v="todo"]').textContent = "Toda la app";
  const fila = document.querySelector('[data-w="proteccion"]').lastElementChild.querySelector("span");
  fila.textContent = "Las pestañas que no usas se duermen";
  $("bg-msg").textContent = "Fotos, GIF o videos. Se guardan solo en tu teléfono.";

  addEventListener("load", () => {
    const pista = document.createElement("p");
    pista.className = "fine";
    pista.textContent = "Arrastra para mover. Con dos dedos: agrandar y girar. Dos toques: forma normal.";
    $("opts").before(pista);
    pista.style.margin = "0 0 12px";
    di("hola");
  });
})();
