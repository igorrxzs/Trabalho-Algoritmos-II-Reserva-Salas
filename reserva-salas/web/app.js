let sessao = JSON.parse(sessionStorage.getItem("sessao") || "null");
let espacos = [];
let inicioSemana = segundaDa(new Date());
let reservaRecusando = null;

const $ = (id) => document.getElementById(id);

const DIAS = ["Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"];
const HORA_INI = 7;
const HORA_FIM = 22;
const ALTURA = 44;

const ROTULO = {
  PENDENTE: "Pendente",
  APROVADA: "Aprovada",
  RECUSADA: "Recusada",
  CANCELADA: "Cancelada"
};

function segundaDa(d) {
  const x = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  const dow = (x.getDay() + 6) % 7;

  x.setDate(x.getDate() - dow);

  return x;
}

function iso(d) {
  return d.getFullYear() + "-" +
    String(d.getMonth() + 1).padStart(2, "0") + "-" +
    String(d.getDate()).padStart(2, "0");
}

function br(dataIso) {
  const [a, m, d] = dataIso.split("-");
  return d + "/" + m + "/" + a;
}

function hm(h) {
  const [H, M] = h.split(":");
  return Number(H) + Number(M) / 60;
}

function toast(msg) {
  const t = $("toast");

  t.textContent = msg;
  t.hidden = false;

  setTimeout(() => {
    t.hidden = true;
  }, 3200);
}

async function api(caminho, opcoes = {}) {
  const cab = { "Content-Type": "application/json" };

  if (sessao) {
    cab["Authorization"] = "Bearer " + sessao.token;
  }

  const resp = await fetch("/api" + caminho, {
    ...opcoes,
    headers: cab
  });

  const dados = await resp.json();

  if (!resp.ok) {
    throw new Error(dados.erro || "Erro inesperado.");
  }

  return dados;
}

$("form-login").addEventListener("submit", async (e) => {
  e.preventDefault();
  $("login-erro").hidden = true;

  try {
    sessao = await api("/login", {
      method: "POST",
      body: JSON.stringify({
        login: $("login").value,
        senha: $("senha").value
      })
    });

    sessionStorage.setItem("sessao", JSON.stringify(sessao));
    iniciar();

  } catch (err) {
    $("login-erro").textContent = err.message;
    $("login-erro").hidden = false;
  }
});

$("btn-sair").addEventListener("click", () => {
  sessionStorage.removeItem("sessao");
  sessao = null;

  $("app").hidden = true;
  $("tela-login").hidden = false;
  $("senha").value = "";
});

async function iniciar() {
  $("tela-login").hidden = true;
  $("app").hidden = false;

  $("user-nome").textContent = sessao.nome;
  $("user-perfil").textContent = sessao.perfil === "PROFESSOR"
    ? "Professor"
    : "Coordenação";

  espacos = await api("/espacos");

  $("cal-espaco").innerHTML =
    '<option value="0">Todos os espaços</option>' +
    espacos.map((e) =>
      `<option value="${e.id}">${e.nome}</option>`
    ).join("");

  montarMenu();

  $("r-data").min = iso(new Date());
  $("r-data").value = iso(new Date());

  irPara("calendario");
}

function montarMenu() {
  const itens = [["calendario", "Calendário"]];

  if (sessao.perfil === "PROFESSOR") {
    itens.push(
      ["nova", "Solicitar reserva"],
      ["minhas", "Minhas reservas"]
    );
  } else {
    itens.push(["painel", "Painel de aprovação"]);
  }

  $("nav").innerHTML = itens.map(([id, nome]) =>
    `<button data-v="${id}">${nome}</button>`
  ).join("");

  $("nav").querySelectorAll("button").forEach((b) => {
    b.addEventListener("click", () => irPara(b.dataset.v));
  });
}

function irPara(v) {
  document.querySelectorAll(".view").forEach((s) => {
    s.hidden = s.id !== "v-" + v;
  });

  $("nav").querySelectorAll("button").forEach((b) => {
    b.classList.toggle("ativo", b.dataset.v === v);
  });

  if (v === "calendario") desenharCalendario();
  if (v === "minhas") carregarMinhas();
  if (v === "painel") carregarPainel();
}

async function desenharCalendario() {
  const fim = new Date(inicioSemana);
  fim.setDate(fim.getDate() + 5);

  $("cal-periodo").textContent =
    "Semana de " + br(iso(inicioSemana)) + " a " + br(iso(fim));

  let lista = await api(
    "/reservas?de=" + iso(inicioSemana) + "&ate=" + iso(fim)
  );

  const esp = Number($("cal-espaco").value);

  lista = lista.filter((r) =>
    (r.status === "APROVADA" || r.status === "PENDENTE") &&
    (!esp || r.espacoId === esp)
  );

  const hoje = iso(new Date());

  let html = '<div class="grade"><div class="cab"></div>';
  const datas = [];

  for (let i = 0; i < 6; i++) {
    const d = new Date(inicioSemana);
    d.setDate(d.getDate() + i);

    datas.push(iso(d));

    html += `<div class="cab ${iso(d) === hoje ? "hoje" : ""}">
      ${DIAS[i]}
      <small>${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}</small>
    </div>`;
  }

  html += '<div class="horas">';

  for (let h = HORA_INI; h < HORA_FIM; h++) {
    html += `<div>${String(h).padStart(2, "0")}:00</div>`;
  }

  html += "</div>";

  datas.forEach((dt) => {
    html += '<div class="dia">';

    for (let h = HORA_INI; h < HORA_FIM; h++) {
      html += '<div class="faixa"></div>';
    }

    lista.filter((r) => r.data === dt).forEach((r) => {
      const top = (hm(r.inicio) - HORA_INI) * ALTURA;
      const alt = Math.max(
        (hm(r.fim) - hm(r.inicio)) * ALTURA - 2,
        22
      );

      html += `<div class="evento ${r.status}" style="top:${top}px;height:${alt}px" title="${r.espaco} · ${r.professor} · ${r.finalidade}">
        <b>${r.espaco}</b>${r.inicio}–${r.fim} · ${r.professor.split(" ")[0]}
      </div>`;
    });

    html += "</div>";
  });

  $("grade").innerHTML = html + "</div>";
}

$("cal-ant").onclick = () => {
  inicioSemana.setDate(inicioSemana.getDate() - 7);
  desenharCalendario();
};

$("cal-prox").onclick = () => {
  inicioSemana.setDate(inicioSemana.getDate() + 7);
  desenharCalendario();
};

$("cal-hoje").onclick = () => {
  inicioSemana = segundaDa(new Date());
  desenharCalendario();
};

$("cal-espaco").onchange = desenharCalendario;

$("btn-consultar").addEventListener("click", async () => {
  $("r-erro").hidden = true;
  $("r-espaco").value = "";
  $("btn-enviar").disabled = true;

  const q = new URLSearchParams({
    data: $("r-data").value,
    inicio: $("r-inicio").value,
    fim: $("r-fim").value,
    tipo: $("r-tipo").value
  });

  if (!$("r-data").value || $("r-fim").value <= $("r-inicio").value) {
    $("lista-disp").innerHTML =
      '<div class="alerta erro">Informe uma data e um horário final maior que o inicial.</div>';

    return;
  }

  const lista = await api("/disponibilidade?" + q);

  $("lista-disp").innerHTML = lista.map((e) => `
    <div class="item">
      <div class="info">
        <b>${e.nome}</b>
        <span>${e.tipo === "LABORATORIO" ? "Laboratório" : "Sala"} · ${e.capacidade} lugares</span>
      </div>
      ${e.livre
        ? `<div>
            <span class="selo livre">Livre</span>
            <button class="btn pequeno" data-esc="${e.id}" data-nome="${e.nome}">Escolher</button>
          </div>`
        : '<span class="selo ocupado">Ocupado</span>'}
    </div>
  `).join("");

  $("lista-disp").className = "";

  $("lista-disp").querySelectorAll("[data-esc]").forEach((b) => {
    b.addEventListener("click", () => {
      $("r-espaco").value = b.dataset.esc;
      $("btn-enviar").disabled = false;

      $("lista-disp").querySelectorAll("[data-esc]").forEach((x) => {
        x.textContent = "Escolher";
      });

      b.textContent = "✓ Escolhido";
    });
  });
});

$("form-reserva").addEventListener("submit", async (e) => {
  e.preventDefault();
  $("r-erro").hidden = true;

  try {
    await api("/reservas", {
      method: "POST",
      body: JSON.stringify({
        espacoId: Number($("r-espaco").value),
        data: $("r-data").value,
        inicio: $("r-inicio").value,
        fim: $("r-fim").value,
        finalidade: $("r-fin").value
      })
    });

    toast("Solicitação enviada para a coordenação!");

    $("r-fin").value = "";
    $("btn-enviar").disabled = true;

    irPara("minhas");

  } catch (err) {
    $("r-erro").textContent = err.message;
    $("r-erro").hidden = false;
  }
});

async function carregarMinhas() {
  const lista = await api("/reservas?minhas=1");

  $("lista-minhas").innerHTML = lista.length
    ? lista.map((r) => `
        <div class="item">
          <div class="info">
            <b>${r.espaco}</b>
            <span>${br(r.data)} · ${r.inicio}–${r.fim} · ${r.finalidade}</span>
            ${r.justificativa
              ? `<div class="justif">Motivo da recusa: ${r.justificativa}</div>`
              : ""}
          </div>

          <div>
            <span class="selo ${r.status}">${ROTULO[r.status]}</span>
            ${r.status === "PENDENTE" || r.status === "APROVADA"
              ? `<button class="btn pequeno" data-cancelar="${r.id}">Cancelar</button>`
              : ""}
          </div>
        </div>
      `).join("")
    : '<div class="vazio">Você ainda não fez nenhuma solicitação.</div>';

  $("lista-minhas").querySelectorAll("[data-cancelar]").forEach((b) => {
    b.addEventListener("click", async () => {
      try {
        await api("/reservas/" + b.dataset.cancelar + "/cancelar", {
          method: "POST",
          body: "{}"
        });

        toast("Reserva cancelada.");
        carregarMinhas();

      } catch (err) {
        toast(err.message);
      }
    });
  });
}

async function carregarPainel() {
  const todas = await api("/reservas");

  const pend = todas.filter((r) => r.status === "PENDENTE");

  const hist = todas.filter((r) =>
    r.status === "APROVADA" || r.status === "RECUSADA"
  ).reverse();

  $("resumo").innerHTML = [
    ["Pendentes", pend.length],
    ["Aprovadas", todas.filter((r) => r.status === "APROVADA").length],
    ["Recusadas", todas.filter((r) => r.status === "RECUSADA").length]
  ].map(([n, v]) =>
    `<div class="cartao"><small>${n}</small><strong>${v}</strong></div>`
  ).join("");

  $("lista-pendentes").innerHTML = pend.length
    ? pend.map((r) => `
        <div class="item">
          <div class="info">
            <b>${r.espaco} · ${br(r.data)} · ${r.inicio}–${r.fim}</b>
            <span>${r.professor} — ${r.finalidade}</span>
          </div>

          <div class="acoes">
            <button class="btn pequeno primario" data-aprovar="${r.id}">Aprovar</button>
            <button class="btn pequeno" data-recusar="${r.id}" data-info="${r.espaco} · ${br(r.data)} · ${r.professor}">Recusar</button>
          </div>
        </div>
      `).join("")
    : '<div class="vazio">Nenhuma solicitação pendente. 🎉</div>';

  $("lista-historico").innerHTML = hist.length
    ? hist.map((r) => `
        <div class="item">
          <div class="info">
            <b>${r.espaco} · ${br(r.data)} · ${r.inicio}–${r.fim}</b>
            <span>${r.professor} — ${r.finalidade}</span>
            ${r.justificativa
              ? `<div class="justif">Justificativa: ${r.justificativa}</div>`
              : ""}
          </div>

          <span class="selo ${r.status}">${ROTULO[r.status]}</span>
        </div>
      `).join("")
    : '<div class="vazio">Sem decisões ainda.</div>';

  $("lista-pendentes").querySelectorAll("[data-aprovar]").forEach((b) => {
    b.addEventListener("click", async () => {
      try {
        await api("/reservas/" + b.dataset.aprovar + "/aprovar", {
          method: "POST",
          body: "{}"
        });

        toast("Reserva aprovada.");

      } catch (err) {
        toast(err.message);
      }

      carregarPainel();
    });
  });

  $("lista-pendentes").querySelectorAll("[data-recusar]").forEach((b) => {
    b.addEventListener("click", () => {
      reservaRecusando = b.dataset.recusar;
      $("recusa-info").textContent = b.dataset.info;
      $("recusa-just").value = "";
      $("modal").hidden = false;
    });
  });
}

$("recusa-cancelar").onclick = () => {
  $("modal").hidden = true;
};

$("form-recusa").addEventListener("submit", async (e) => {
  e.preventDefault();

  try {
    await api("/reservas/" + reservaRecusando + "/recusar", {
      method: "POST",
      body: JSON.stringify({
        justificativa: $("recusa-just").value
      })
    });

    $("modal").hidden = true;
    toast("Reserva recusada.");

  } catch (err) {
    toast(err.message);
  }

  carregarPainel();
});

if (sessao) iniciar();