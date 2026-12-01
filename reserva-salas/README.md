# ReservaLab - Reserva de salas e laboratórios (Grupo 5)

Trabalho de Algoritmos II. Back-end em Java e front-end em HTML/CSS/JS.

## Como executar
Requisito: JDK 17 ou superior instalado (comando `java -version` deve funcionar).

1. Abra um terminal **dentro desta pasta** (a que contém `src` e `web`).
2. Compile e execute no terminal, estando dentro desta pasta:
   ```powershell
   javac --add-modules jdk.httpserver -d src src\Main.java
   java --add-modules jdk.httpserver -cp src Main
   ```
3. Abra o navegador em http://localhost:8080

Para parar o servidor, use Ctrl+C no terminal.

## Logins de teste
| Perfil | Login | Senha |
|---|---|---|
| Professor | adminrebirth | 123 |
| Professor | prof.rogerio | 123 |
| Coordenação | donorebirth | 1234 |

## Estrutura
- `src/Main.java`: back-end (modelo, regras de negócio e API REST). Dados em memória com `ArrayList`; ao reiniciar o servidor, os dados voltam ao estado inicial.
- `web/index.html`, `web/style.css`, `web/app.js`: front-end.

## Regras principais
- Só professores solicitam reservas; só a coordenação aprova ou recusa.
- Somente reservas **aprovadas** bloqueiam o horário de um espaço.
- Recusar exige justificativa. Não é possível reservar datas passadas.

## Rotas da API
| Método | Rota | Quem usa |
|---|---|---|
| POST | /api/login | todos |
| GET | /api/espacos | logado |
| GET | /api/disponibilidade?data=&inicio=&fim=&tipo= | logado |
| GET | /api/reservas (filtros: status, minhas, de, ate) | logado |
| POST | /api/reservas | professor |
| POST | /api/reservas/{id}/aprovar | coordenação |
| POST | /api/reservas/{id}/recusar | coordenação |
| POST | /api/reservas/{id}/cancelar | professor (dono da reserva) |
