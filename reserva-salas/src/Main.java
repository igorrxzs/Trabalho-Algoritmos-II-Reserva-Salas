import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/**
 * Sistema de Reserva de Salas e Laboratorios - Grupo 5
 * Back-end em Java puro (JDK 17+), sem dependencias externas.
 * Dados em memoria (ArrayList). Execute na pasta do projeto: java src/Main.java
 */
public class Main {

    // ===================== MODELO =====================
    static class Usuario {
        int id; String nome; String login; String senha; String perfil; // PROFESSOR | COORDENADOR
        Usuario(int id, String nome, String login, String senha, String perfil) {
            this.id = id; this.nome = nome; this.login = login; this.senha = senha; this.perfil = perfil;
        }
    }
    static class Espaco {
        int id; String nome; String tipo; int capacidade; // SALA | LABORATORIO
        Espaco(int id, String nome, String tipo, int capacidade) {
            this.id = id; this.nome = nome; this.tipo = tipo; this.capacidade = capacidade;
        }
    }
    static class Reserva {
        int id; int espacoId; int professorId; LocalDate data; LocalTime inicio; LocalTime fim;
        String finalidade; String status = "PENDENTE"; // PENDENTE | APROVADA | RECUSADA | CANCELADA
        String justificativa = "";
    }

    // ===================== "BANCO" EM MEMORIA =====================
    static final List<Usuario> usuarios = new ArrayList<>();
    static final List<Espaco> espacos = new ArrayList<>();
    static final List<Reserva> reservas = new ArrayList<>();
    static final Map<String, Usuario> sessoes = new HashMap<>();
    static int proxReserva = 1;

    static void seed() {
        usuarios.add(new Usuario(1, "Admin Rebirth", "adminrebirth", "123", "PROFESSOR"));
        usuarios.add(new Usuario(2, "Rogério Tergolina", "prof.rogerio", "123", "PROFESSOR"));
        usuarios.add(new Usuario(3, "Dono Rebirth", "donorebirth", "1234", "COORDENADOR"));
        espacos.add(new Espaco(1, "Laboratório de Informática 1", "LABORATORIO", 30));
        espacos.add(new Espaco(2, "Laboratório de Informática 2", "LABORATORIO", 25));
        espacos.add(new Espaco(3, "Laboratório de Redes", "LABORATORIO", 20));
        espacos.add(new Espaco(4, "Sala 101", "SALA", 40));
        espacos.add(new Espaco(5, "Sala 102", "SALA", 35));
        espacos.add(new Espaco(6, "Auditório", "SALA", 120));
        LocalDate hoje = LocalDate.now();
        criarSeed(1, 1, hoje, "08:00", "10:00", "Aula de Algoritmos II", "APROVADA");
        criarSeed(2, 2, hoje.plusDays(1), "14:00", "16:00", "Aula de Banco de Dados", "PENDENTE");
        criarSeed(1, 4, hoje.plusDays(2), "19:00", "21:00", "Revisão para prova", "PENDENTE");
    }
    static void criarSeed(int prof, int esp, LocalDate d, String ini, String fim, String fin, String st) {
        Reserva r = new Reserva();
        r.id = proxReserva++; r.professorId = prof; r.espacoId = esp; r.data = d;
        r.inicio = LocalTime.parse(ini); r.fim = LocalTime.parse(fim); r.finalidade = fin; r.status = st;
        reservas.add(r);
    }

    // ===================== REGRAS DE NEGOCIO =====================
    // Somente reservas APROVADAS bloqueiam o horario; pendentes aguardam a coordenacao.
    static boolean conflita(int espacoId, LocalDate d, LocalTime ini, LocalTime fim, int ignorarId) {
        for (Reserva r : reservas) {
            if (r.id == ignorarId || r.espacoId != espacoId || !r.data.equals(d)) continue;
            if (!r.status.equals("APROVADA")) continue;
            if (ini.isBefore(r.fim) && fim.isAfter(r.inicio)) return true;
        }
        return false;
    }
    static Espaco espaco(int id) { for (Espaco e : espacos) if (e.id == id) return e; return null; }
    static Usuario usuario(int id) { for (Usuario u : usuarios) if (u.id == id) return u; return null; }
    static Reserva reserva(int id) { for (Reserva r : reservas) if (r.id == id) return r; return null; }

    // ===================== JSON MINIMO =====================
    static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "");
    }
    static String jReserva(Reserva r) {
        Espaco e = espaco(r.espacoId); Usuario p = usuario(r.professorId);
        return "{\"id\":" + r.id + ",\"espacoId\":" + r.espacoId + ",\"espaco\":\"" + esc(e.nome) + "\",\"tipo\":\"" + e.tipo
            + "\",\"professorId\":" + r.professorId + ",\"professor\":\"" + esc(p.nome) + "\",\"data\":\"" + r.data
            + "\",\"inicio\":\"" + r.inicio + "\",\"fim\":\"" + r.fim + "\",\"finalidade\":\"" + esc(r.finalidade)
            + "\",\"status\":\"" + r.status + "\",\"justificativa\":\"" + esc(r.justificativa) + "\"}";
    }
    static String jEspaco(Espaco e) {
        return "{\"id\":" + e.id + ",\"nome\":\"" + esc(e.nome) + "\",\"tipo\":\"" + e.tipo + "\",\"capacidade\":" + e.capacidade + "}";
    }
    // le um campo de um JSON plano {"a":"b","c":1}
    static String campo(String json, String nome) {
        Matcher m = Pattern.compile("\"" + nome + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|[-0-9.]+)").matcher(json);
        if (!m.find()) return null;
        return m.group(2) != null ? m.group(2).replace("\\\"", "\"").replace("\\\\", "\\") : m.group(1);
    }

    // ===================== HTTP =====================
    static void enviar(HttpExchange ex, int code, String body, String tipo) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", tipo + "; charset=utf-8");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }
    static void erro(HttpExchange ex, int code, String msg) throws IOException {
        enviar(ex, code, "{\"erro\":\"" + esc(msg) + "\"}", "application/json");
    }
    static String corpo(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }
    static Usuario autenticado(HttpExchange ex) {
        String t = ex.getRequestHeaders().getFirst("Authorization");
        return t == null ? null : sessoes.get(t.replace("Bearer ", ""));
    }
    static Map<String, String> query(HttpExchange ex) {
        Map<String, String> mapa = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) return mapa;
        for (String par : q.split("&")) {
            String[] kv = par.split("=", 2);
            mapa.put(java.net.URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                     kv.length > 1 ? java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        return mapa;
    }

    static void api(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String metodo = ex.getRequestMethod();
        try {
            // ---- login ----
            if (path.equals("/api/login") && metodo.equals("POST")) {
                String b = corpo(ex);
                String login = campo(b, "login"), senha = campo(b, "senha");
                for (Usuario u : usuarios) {
                    if (u.login.equals(login) && u.senha.equals(senha)) {
                        String token = UUID.randomUUID().toString();
                        sessoes.put(token, u);
                        enviar(ex, 200, "{\"token\":\"" + token + "\",\"nome\":\"" + esc(u.nome)
                            + "\",\"perfil\":\"" + u.perfil + "\",\"id\":" + u.id + "}", "application/json");
                        return;
                    }
                }
                erro(ex, 401, "Login ou senha inválidos.");
                return;
            }
            Usuario logado = autenticado(ex);
            if (logado == null) { erro(ex, 401, "Não autenticado."); return; }

            // ---- espacos ----
            if (path.equals("/api/espacos") && metodo.equals("GET")) {
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < espacos.size(); i++) { if (i > 0) sb.append(","); sb.append(jEspaco(espacos.get(i))); }
                enviar(ex, 200, sb.append("]").toString(), "application/json");
                return;
            }
            // ---- consultar disponibilidade ----
            if (path.equals("/api/disponibilidade") && metodo.equals("GET")) {
                Map<String, String> q = query(ex);
                LocalDate d = LocalDate.parse(q.get("data"));
                LocalTime ini = LocalTime.parse(q.get("inicio")), fim = LocalTime.parse(q.get("fim"));
                StringBuilder sb = new StringBuilder("[");
                boolean primeiro = true;
                for (Espaco e : espacos) {
                    String tipo = q.get("tipo");
                    if (tipo != null && !tipo.isEmpty() && !e.tipo.equals(tipo)) continue;
                    boolean livre = !conflita(e.id, d, ini, fim, -1);
                    if (!primeiro) sb.append(",");
                    primeiro = false;
                    sb.append("{\"id\":").append(e.id).append(",\"nome\":\"").append(esc(e.nome)).append("\",\"tipo\":\"")
                      .append(e.tipo).append("\",\"capacidade\":").append(e.capacidade).append(",\"livre\":").append(livre).append("}");
                }
                enviar(ex, 200, sb.append("]").toString(), "application/json");
                return;
            }
            // ---- listar reservas ----
            if (path.equals("/api/reservas") && metodo.equals("GET")) {
                Map<String, String> q = query(ex);
                String status = q.getOrDefault("status", "");
                boolean minhas = "1".equals(q.get("minhas"));
                String de = q.get("de"), ate = q.get("ate");
                List<Reserva> lista = new ArrayList<>(reservas);
                lista.sort(Comparator.comparing((Reserva r) -> r.data).thenComparing(r -> r.inicio));
                StringBuilder sb = new StringBuilder("[");
                boolean primeiro = true;
                for (Reserva r : lista) {
                    if (!status.isEmpty() && !r.status.equals(status)) continue;
                    if (minhas && r.professorId != logado.id) continue;
                    if (de != null && r.data.isBefore(LocalDate.parse(de))) continue;
                    if (ate != null && r.data.isAfter(LocalDate.parse(ate))) continue;
                    if (!primeiro) sb.append(",");
                    primeiro = false;
                    sb.append(jReserva(r));
                }
                enviar(ex, 200, sb.append("]").toString(), "application/json");
                return;
            }
            // ---- solicitar reserva ----
            if (path.equals("/api/reservas") && metodo.equals("POST")) {
                if (!logado.perfil.equals("PROFESSOR")) { erro(ex, 403, "Somente professores solicitam reservas."); return; }
                String b = corpo(ex);
                int espId = Integer.parseInt(campo(b, "espacoId"));
                LocalDate d = LocalDate.parse(campo(b, "data"));
                LocalTime ini = LocalTime.parse(campo(b, "inicio")), fim = LocalTime.parse(campo(b, "fim"));
                String fin = campo(b, "finalidade");
                if (espaco(espId) == null) { erro(ex, 400, "Espaço inexistente."); return; }
                if (fin == null || fin.trim().isEmpty()) { erro(ex, 400, "Informe a finalidade."); return; }
                if (!fim.isAfter(ini)) { erro(ex, 400, "O horário final deve ser depois do inicial."); return; }
                if (d.isBefore(LocalDate.now())) { erro(ex, 400, "Não é possível reservar datas passadas."); return; }
                if (conflita(espId, d, ini, fim, -1)) { erro(ex, 409, "Horário indisponível: já existe reserva aprovada nesse período."); return; }
                Reserva r = new Reserva();
                r.id = proxReserva++; r.espacoId = espId; r.professorId = logado.id; r.data = d;
                r.inicio = ini; r.fim = fim; r.finalidade = fin.trim();
                reservas.add(r);
                enviar(ex, 201, jReserva(r), "application/json");
                return;
            }
            // ---- aprovar / recusar / cancelar ----
            Matcher m = Pattern.compile("/api/reservas/(\\d+)/(aprovar|recusar|cancelar)").matcher(path);
            if (m.matches() && metodo.equals("POST")) {
                Reserva r = reserva(Integer.parseInt(m.group(1)));
                if (r == null) { erro(ex, 404, "Reserva não encontrada."); return; }
                String acao = m.group(2);
                if (acao.equals("cancelar")) {
                    if (r.professorId != logado.id) { erro(ex, 403, "Você só pode cancelar suas reservas."); return; }
                    if (r.status.equals("RECUSADA") || r.status.equals("CANCELADA")) { erro(ex, 400, "Reserva já encerrada."); return; }
                    r.status = "CANCELADA";
                } else {
                    if (!logado.perfil.equals("COORDENADOR")) { erro(ex, 403, "Somente a coordenação avalia reservas."); return; }
                    if (!r.status.equals("PENDENTE")) { erro(ex, 400, "Somente reservas pendentes podem ser avaliadas."); return; }
                    if (acao.equals("aprovar")) {
                        if (conflita(r.espacoId, r.data, r.inicio, r.fim, r.id)) { erro(ex, 409, "Conflito com outra reserva já aprovada."); return; }
                        r.status = "APROVADA";
                    } else {
                        String just = campo(corpo(ex), "justificativa");
                        if (just == null || just.trim().isEmpty()) { erro(ex, 400, "Informe a justificativa da recusa."); return; }
                        r.status = "RECUSADA"; r.justificativa = just.trim();
                    }
                }
                enviar(ex, 200, jReserva(r), "application/json");
                return;
            }
            erro(ex, 404, "Rota não encontrada.");
        } catch (Exception e) {
            erro(ex, 400, "Requisição inválida: " + e.getMessage());
        }
    }

    static void estatico(HttpExchange ex) throws IOException {
        String p = ex.getRequestURI().getPath();
        if (p.equals("/")) p = "/index.html";
        Path base = Paths.get("web").toAbsolutePath().normalize();
        Path arq = base.resolve(p.substring(1)).normalize();
        if (!arq.startsWith(base) || !Files.isRegularFile(arq)) { enviar(ex, 404, "Não encontrado", "text/plain"); return; }
        String tipo = p.endsWith(".css") ? "text/css" : p.endsWith(".js") ? "application/javascript" : "text/html";
        enviar(ex, 200, Files.readString(arq), tipo);
    }

    public static void main(String[] args) throws Exception {
        seed();
        int porta = 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(porta), 0);
        server.createContext("/api", Main::api);
        server.createContext("/", Main::estatico);
        server.start();
        System.out.println("Sistema de Reserva de Salas rodando em http://localhost:" + porta);
        System.out.println("Logins de teste: adminrebirth/123 (professor) | donorebirth/1234 (coordenacao)");
    }
}
