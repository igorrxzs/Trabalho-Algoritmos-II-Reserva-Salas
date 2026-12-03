import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Main {

    static Espaco[] espacos = new Espaco[6];
    static ArrayList<Usuario> usuarios = new ArrayList<>();
    static ArrayList<Reserva> reservas = new ArrayList<>();
    static HashMap<String, Usuario> sessoes = new HashMap<>();

    static int proxReserva = 1;

    static void carregarDadosIniciais() {
        usuarios.add(new Professor(1, "Admin Rebirth", "adminrebirth", "123"));
        usuarios.add(new Professor(2, "Rogério Tergolina", "prof.rogerio", "123"));
        usuarios.add(new Coordenador(3, "Dono Rebirth", "donorebirth", "1234"));

        espacos[0] = new Laboratorio(1, "Laboratório de Informática 1", 30);
        espacos[1] = new Laboratorio(2, "Laboratório de Informática 2", 25);
        espacos[2] = new Laboratorio(3, "Laboratório de Redes", 20);
        espacos[3] = new Sala(4, "Sala 101", 40);
        espacos[4] = new Sala(5, "Sala 102", 35);
        espacos[5] = new Sala(6, "Auditório", 120);

        LocalDate hoje = LocalDate.now();

        criarReservaInicial(1, 1, hoje, "08:00", "10:00", "Aula de Algoritmos II", true);
        criarReservaInicial(2, 2, hoje.plusDays(1), "14:00", "16:00", "Aula de Banco de Dados", false);
        criarReservaInicial(1, 4, hoje.plusDays(2), "19:00", "21:00", "Revisão para prova", false);
    }

    static void criarReservaInicial(int professorId, int espacoId, LocalDate data,
                                    String inicio, String fim, String finalidade, boolean aprovada) {
        Reserva r = new Reserva(proxReserva, espacoId, professorId, data,
                LocalTime.parse(inicio), LocalTime.parse(fim), finalidade);

        proxReserva++;

        if (aprovada) {
            r.aprovar();
        }

        reservas.add(r);
    }

    static Espaco buscarEspaco(int id) {
        for (int i = 0; i < espacos.length; i++) {
            if (espacos[i].getId() == id) {
                return espacos[i];
            }
        }

        return null;
    }

    static Usuario buscarUsuario(int id) {
        for (int i = 0; i < usuarios.size(); i++) {
            if (usuarios.get(i).getId() == id) {
                return usuarios.get(i);
            }
        }

        return null;
    }

    static Reserva buscarReserva(int id) {
        for (int i = 0; i < reservas.size(); i++) {
            if (reservas.get(i).getId() == id) {
                return reservas.get(i);
            }
        }

        return null;
    }

    static boolean existeConflito(int espacoId, LocalDate data, LocalTime inicio,
                                  LocalTime fim, int ignorarId) {
        for (int i = 0; i < reservas.size(); i++) {
            Reserva r = reservas.get(i);

            if (r.getId() == ignorarId) {
                continue;
            }

            if (r.getStatus().equals("APROVADA") && r.sobrepoe(espacoId, data, inicio, fim)) {
                return true;
            }
        }

        return false;
    }

    static String escapar(String texto) {
        if (texto == null) {
            return "";
        }

        return texto.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", " ")
                .replace("\r", "");
    }

    static String campo(String json, String nome) {
        Pattern p = Pattern.compile("\"" + nome + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|[-0-9.]+)");
        Matcher m = p.matcher(json);

        if (!m.find()) {
            return null;
        }

        if (m.group(2) != null) {
            return m.group(2).replace("\\\"", "\"").replace("\\\\", "\\");
        }

        return m.group(1);
    }

    static String reservaParaJson(Reserva r) {
        Espaco e = buscarEspaco(r.getEspacoId());
        Usuario p = buscarUsuario(r.getProfessorId());

        return "{\"id\":" + r.getId()
                + ",\"espacoId\":" + r.getEspacoId()
                + ",\"espaco\":\"" + escapar(e.getNome()) + "\""
                + ",\"tipo\":\"" + e.getTipo() + "\""
                + ",\"professorId\":" + r.getProfessorId()
                + ",\"professor\":\"" + escapar(p.getNome()) + "\""
                + ",\"data\":\"" + r.getData() + "\""
                + ",\"inicio\":\"" + r.getInicio() + "\""
                + ",\"fim\":\"" + r.getFim() + "\""
                + ",\"finalidade\":\"" + escapar(r.getFinalidade()) + "\""
                + ",\"status\":\"" + r.getStatus() + "\""
                + ",\"justificativa\":\"" + escapar(r.getJustificativa()) + "\"}";
    }

    static void enviar(HttpExchange ex, int codigo, String corpo, String tipo) throws IOException {
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);

        ex.getResponseHeaders().set("Content-Type", tipo + "; charset=utf-8");
        ex.sendResponseHeaders(codigo, bytes.length);

        OutputStream os = ex.getResponseBody();
        os.write(bytes);
        os.close();
    }

    static void erro(HttpExchange ex, int codigo, String mensagem) throws IOException {
        enviar(ex, codigo, "{\"erro\":\"" + escapar(mensagem) + "\"}", "application/json");
    }

    static String lerCorpo(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    static Usuario usuarioLogado(HttpExchange ex) {
        String cabecalho = ex.getRequestHeaders().getFirst("Authorization");

        if (cabecalho == null) {
            return null;
        }

        String token = cabecalho.replace("Bearer ", "");

        return sessoes.get(token);
    }

    static HashMap<String, String> lerParametros(HttpExchange ex) {
        HashMap<String, String> mapa = new HashMap<>();
        String consulta = ex.getRequestURI().getRawQuery();

        if (consulta == null) {
            return mapa;
        }

        String[] pares = consulta.split("&");

        for (int i = 0; i < pares.length; i++) {
            String[] kv = pares[i].split("=", 2);
            String chave = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String valor = "";

            if (kv.length > 1) {
                valor = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
            }

            mapa.put(chave, valor);
        }

        return mapa;
    }

    static void api(HttpExchange ex) throws IOException {
        String caminho = ex.getRequestURI().getPath();
        String metodo = ex.getRequestMethod();

        try {
            if (caminho.equals("/api/login") && metodo.equals("POST")) {
                String corpo = lerCorpo(ex);
                String login = campo(corpo, "login");
                String senha = campo(corpo, "senha");

                for (int i = 0; i < usuarios.size(); i++) {
                    Usuario u = usuarios.get(i);

                    if (u.getLogin().equals(login) && u.senhaConfere(senha)) {
                        String token = UUID.randomUUID().toString();
                        sessoes.put(token, u);

                        enviar(ex, 200,
                                "{\"token\":\"" + token
                                        + "\",\"nome\":\"" + escapar(u.getNome())
                                        + "\",\"perfil\":\"" + u.getPerfil()
                                        + "\",\"id\":" + u.getId() + "}",
                                "application/json");
                        return;
                    }
                }

                erro(ex, 401, "Login ou senha inválidos.");
                return;
            }

            Usuario logado = usuarioLogado(ex);

            if (logado == null) {
                erro(ex, 401, "Não autenticado.");
                return;
            }

            if (caminho.equals("/api/espacos") && metodo.equals("GET")) {
                String json = "[";

                for (int i = 0; i < espacos.length; i++) {
                    if (i > 0) {
                        json += ",";
                    }

                    json += espacos[i].toJson();
                }

                json += "]";

                enviar(ex, 200, json, "application/json");
                return;
            }

            if (caminho.equals("/api/disponibilidade") && metodo.equals("GET")) {
                HashMap<String, String> q = lerParametros(ex);

                LocalDate data = LocalDate.parse(q.get("data"));
                LocalTime inicio = LocalTime.parse(q.get("inicio"));
                LocalTime fim = LocalTime.parse(q.get("fim"));
                String tipo = q.get("tipo");

                String json = "[";
                boolean primeiro = true;

                for (int i = 0; i < espacos.length; i++) {
                    Espaco e = espacos[i];

                    if (tipo != null && !tipo.isEmpty() && !e.getTipo().equals(tipo)) {
                        continue;
                    }

                    boolean livre = !existeConflito(e.getId(), data, inicio, fim, -1);

                    if (!primeiro) {
                        json += ",";
                    }

                    primeiro = false;

                    json += "{\"id\":" + e.getId()
                            + ",\"nome\":\"" + escapar(e.getNome())
                            + "\",\"tipo\":\"" + e.getTipo()
                            + "\",\"capacidade\":" + e.getCapacidade()
                            + ",\"livre\":" + livre + "}";
                }

                json += "]";

                enviar(ex, 200, json, "application/json");
                return;
            }

            if (caminho.equals("/api/reservas") && metodo.equals("GET")) {
                HashMap<String, String> q = lerParametros(ex);

                String status = q.get("status");
                boolean soMinhas = "1".equals(q.get("minhas"));
                String de = q.get("de");
                String ate = q.get("ate");

                ArrayList<Reserva> lista = new ArrayList<>(reservas);
                Collections.sort(lista);

                String json = "[";
                boolean primeiro = true;

                for (int i = 0; i < lista.size(); i++) {
                    Reserva r = lista.get(i);

                    if (status != null && !status.isEmpty() && !r.getStatus().equals(status)) {
                        continue;
                    }

                    if (soMinhas && r.getProfessorId() != logado.getId()) {
                        continue;
                    }

                    if (de != null && r.getData().isBefore(LocalDate.parse(de))) {
                        continue;
                    }

                    if (ate != null && r.getData().isAfter(LocalDate.parse(ate))) {
                        continue;
                    }

                    if (!primeiro) {
                        json += ",";
                    }

                    primeiro = false;
                    json += reservaParaJson(r);
                }

                json += "]";

                enviar(ex, 200, json, "application/json");
                return;
            }

            if (caminho.equals("/api/reservas") && metodo.equals("POST")) {
                if (!logado.podeSolicitarReserva()) {
                    erro(ex, 403, "Somente professores solicitam reservas.");
                    return;
                }

                String corpo = lerCorpo(ex);

                int espacoId = Integer.parseInt(campo(corpo, "espacoId"));
                LocalDate data = LocalDate.parse(campo(corpo, "data"));
                LocalTime inicio = LocalTime.parse(campo(corpo, "inicio"));
                LocalTime fim = LocalTime.parse(campo(corpo, "fim"));
                String finalidade = campo(corpo, "finalidade");

                if (buscarEspaco(espacoId) == null) {
                    erro(ex, 400, "Espaço inexistente.");
                    return;
                }

                if (finalidade == null || finalidade.trim().isEmpty()) {
                    erro(ex, 400, "Informe a finalidade.");
                    return;
                }

                if (!fim.isAfter(inicio)) {
                    erro(ex, 400, "O horário final deve ser depois do inicial.");
                    return;
                }

                if (data.isBefore(LocalDate.now())) {
                    erro(ex, 400, "Não é possível reservar datas passadas.");
                    return;
                }

                if (existeConflito(espacoId, data, inicio, fim, -1)) {
                    erro(ex, 409, "Horário indisponível: já existe reserva aprovada nesse período.");
                    return;
                }

                Reserva nova = new Reserva(proxReserva, espacoId, logado.getId(), data,
                        inicio, fim, finalidade.trim());

                proxReserva++;
                reservas.add(nova);

                enviar(ex, 201, reservaParaJson(nova), "application/json");
                return;
            }

            String[] partes = caminho.split("/");

            if (partes.length == 5 && partes[2].equals("reservas") && metodo.equals("POST")) {
                int id = Integer.parseInt(partes[3]);
                String acao = partes[4];
                Reserva r = buscarReserva(id);

                if (r == null) {
                    erro(ex, 404, "Reserva não encontrada.");
                    return;
                }

                if (acao.equals("cancelar")) {
                    if (r.getProfessorId() != logado.getId()) {
                        erro(ex, 403, "Você só pode cancelar suas reservas.");
                        return;
                    }

                    if (r.getStatus().equals("RECUSADA") || r.getStatus().equals("CANCELADA")) {
                        erro(ex, 400, "Reserva já encerrada.");
                        return;
                    }

                    r.cancelar();

                    enviar(ex, 200, reservaParaJson(r), "application/json");
                    return;
                }

                if (acao.equals("aprovar") || acao.equals("recusar")) {
                    if (!logado.podeAvaliarReserva()) {
                        erro(ex, 403, "Somente a coordenação avalia reservas.");
                        return;
                    }

                    if (!r.getStatus().equals("PENDENTE")) {
                        erro(ex, 400, "Somente reservas pendentes podem ser avaliadas.");
                        return;
                    }

                    if (acao.equals("aprovar")) {
                        if (existeConflito(r.getEspacoId(), r.getData(), r.getInicio(), r.getFim(), r.getId())) {
                            erro(ex, 409, "Conflito com outra reserva já aprovada.");
                            return;
                        }

                        r.aprovar();

                    } else {
                        String justificativa = campo(lerCorpo(ex), "justificativa");

                        if (justificativa == null || justificativa.trim().isEmpty()) {
                            erro(ex, 400, "Informe a justificativa da recusa.");
                            return;
                        }

                        r.recusar(justificativa.trim());
                    }

                    enviar(ex, 200, reservaParaJson(r), "application/json");
                    return;
                }
            }

            erro(ex, 404, "Rota não encontrada.");

        } catch (Exception e) {
            erro(ex, 400, "Requisição inválida: " + e.getMessage());
        }
    }

    static void arquivosEstaticos(HttpExchange ex) throws IOException {
        String caminho = ex.getRequestURI().getPath();

        if (caminho.equals("/")) {
            caminho = "/index.html";
        }

        Path base = Paths.get("web").toAbsolutePath().normalize();
        Path arquivo = base.resolve(caminho.substring(1)).normalize();

        if (!arquivo.startsWith(base) || !Files.isRegularFile(arquivo)) {
            enviar(ex, 404, "Não encontrado", "text/plain");
            return;
        }

        String tipo = "text/html";

        if (caminho.endsWith(".css")) {
            tipo = "text/css";
        } else if (caminho.endsWith(".js")) {
            tipo = "application/javascript";
        }

        enviar(ex, 200, Files.readString(arquivo), tipo);
    }

    public static void main(String[] args) throws Exception {
        carregarDadosIniciais();

        int porta = 8080;

        HttpServer servidor = HttpServer.create(new InetSocketAddress(porta), 0);

        servidor.createContext("/api", Main::api);
        servidor.createContext("/", Main::arquivosEstaticos);

        servidor.start();

        System.out.println("Sistema de Reserva de Salas rodando em http://localhost:" + porta);
        System.out.println("Logins de teste: adminrebirth/123 (professor) | donorebirth/1234 (coordenacao)");
    }
}

abstract class Usuario {
    private int id;
    private String nome;
    private String login;
    private String senha;

    public Usuario(int id, String nome, String login, String senha) {
        this.id = id;
        this.nome = nome;
        this.login = login;
        this.senha = senha;
    }

    public int getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getLogin() {
        return login;
    }

    public boolean senhaConfere(String tentativa) {
        return senha.equals(tentativa);
    }

    public abstract String getPerfil();

    public abstract boolean podeSolicitarReserva();

    public abstract boolean podeAvaliarReserva();
}

class Professor extends Usuario {

    public Professor(int id, String nome, String login, String senha) {
        super(id, nome, login, senha);
    }

    @Override
    public String getPerfil() {
        return "PROFESSOR";
    }

    @Override
    public boolean podeSolicitarReserva() {
        return true;
    }

    @Override
    public boolean podeAvaliarReserva() {
        return false;
    }
}

class Coordenador extends Usuario {

    public Coordenador(int id, String nome, String login, String senha) {
        super(id, nome, login, senha);
    }

    @Override
    public String getPerfil() {
        return "COORDENADOR";
    }

    @Override
    public boolean podeSolicitarReserva() {
        return false;
    }

    @Override
    public boolean podeAvaliarReserva() {
        return true;
    }
}

abstract class Espaco {
    private int id;
    private String nome;
    private int capacidade;

    public Espaco(int id, String nome, int capacidade) {
        this.id = id;
        this.nome = nome;
        this.capacidade = capacidade;
    }

    public int getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public int getCapacidade() {
        return capacidade;
    }

    public abstract String getTipo();

    public String toJson() {
        return "{\"id\":" + id
                + ",\"nome\":\"" + Main.escapar(nome)
                + "\",\"tipo\":\"" + getTipo()
                + "\",\"capacidade\":" + capacidade + "}";
    }
}

class Sala extends Espaco {

    public Sala(int id, String nome, int capacidade) {
        super(id, nome, capacidade);
    }

    @Override
    public String getTipo() {
        return "SALA";
    }
}

class Laboratorio extends Espaco {

    public Laboratorio(int id, String nome, int capacidade) {
        super(id, nome, capacidade);
    }

    @Override
    public String getTipo() {
        return "LABORATORIO";
    }
}

class Reserva implements Comparable<Reserva> {
    private int id;
    private int espacoId;
    private int professorId;
    private LocalDate data;
    private LocalTime inicio;
    private LocalTime fim;
    private String finalidade;
    private String status;
    private String justificativa;

    public Reserva(int id, int espacoId, int professorId, LocalDate data,
                   LocalTime inicio, LocalTime fim, String finalidade) {
        this.id = id;
        this.espacoId = espacoId;
        this.professorId = professorId;
        this.data = data;
        this.inicio = inicio;
        this.fim = fim;
        this.finalidade = finalidade;
        this.status = "PENDENTE";
        this.justificativa = "";
    }

    public int getId() {
        return id;
    }

    public int getEspacoId() {
        return espacoId;
    }

    public int getProfessorId() {
        return professorId;
    }

    public LocalDate getData() {
        return data;
    }

    public LocalTime getInicio() {
        return inicio;
    }

    public LocalTime getFim() {
        return fim;
    }

    public String getFinalidade() {
        return finalidade;
    }

    public String getStatus() {
        return status;
    }

    public String getJustificativa() {
        return justificativa;
    }

    public boolean sobrepoe(int outroEspacoId, LocalDate outraData,
                             LocalTime outroInicio, LocalTime outroFim) {
        return this.espacoId == outroEspacoId
                && this.data.equals(outraData)
                && outroInicio.isBefore(this.fim)
                && outroFim.isAfter(this.inicio);
    }

    public void aprovar() {
        this.status = "APROVADA";
    }

    public void recusar(String motivo) {
        this.status = "RECUSADA";
        this.justificativa = motivo;
    }

    public void cancelar() {
        this.status = "CANCELADA";
    }

    @Override
    public int compareTo(Reserva outra) {
        int resultado = this.data.compareTo(outra.data);

        if (resultado != 0) {
            return resultado;
        }

        return this.inicio.compareTo(outra.inicio);
    }
}