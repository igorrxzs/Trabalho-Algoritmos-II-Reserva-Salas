# Trabalho Algoritmos II - Reserva Salas

Sistema acadêmico para solicitação e gerenciamento de reservas de salas e laboratórios.

## Estrutura
O código-fonte está na pasta [`reserva-salas`](./reserva-salas).

## Como executar
1. Instale o JDK 17 ou superior.
2. Abra um terminal na pasta `reserva-salas`.
3. Compile e inicie o servidor:

   ```powershell
   javac --add-modules jdk.httpserver -d src src\Main.java
   java --add-modules jdk.httpserver -cp src Main
   ```

4. Acesse http://localhost:8080.

Para encerrar, pressione `Ctrl + C` no terminal.

## Logins de teste

| Perfil | Login | Senha |
|---|---|---|
| Professor | `adminrebirth` | `123` |
| Professor | `prof.rogerio` | `123` |
| Coordenação | `donorebirth` | `1234` |

## Tecnologias
- Java
- HTML
- CSS
- JavaScript

Os dados de exemplo ficam em memória e são reiniciados quando o servidor é iniciado novamente.
