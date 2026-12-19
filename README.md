# Tech Challenge FIAP — Fase 3

Backend hospitalar simplificado e modular para **agendamento de consultas**, **envio de lembretes automáticos** e **histórico de pacientes**, com foco em segurança (Spring Security) e comunicação assíncrona entre serviços (RabbitMQ).

> 🚧 Projeto em construção. Este README será completado ao longo do desenvolvimento.

## Serviços

| Módulo | Porta | Responsabilidade |
|---|---|---|
| `agendamento-service` | 8081 | Login/JWT, usuários, criação e edição de consultas, publicação de eventos |
| `notificacao-service` | 8082 | Consome eventos de consulta e envia notificações e lembretes aos pacientes |
| `historico-service` | 8083 | Mantém o histórico de consultas e o disponibiliza via GraphQL |

## Perfis de acesso

| Perfil | Permissões |
|---|---|
| Médico | Visualiza e edita o histórico de consultas |
| Enfermeiro | Registra consultas e acessa o histórico |
| Paciente | Visualiza apenas as próprias consultas |

## Stack

- Java 21
- Spring Boot 3.5 (Web, Security, Data JPA, GraphQL, AMQP, Actuator)
- Spring Cloud 2025.0 e Resilience4j
- PostgreSQL, RabbitMQ e MailHog (via Docker Compose)
- Maven (monorepo multi-módulo com Maven Wrapper)

## Estrutura do repositório

```
tech_challenge_fiap_f3/
├── pom.xml                  # pom pai: versão do Java e gerenciamento de dependências
├── agendamento-service/
├── notificacao-service/
├── historico-service/
├── docs/                    # documentação de arquitetura
└── postman/                 # collections e environments para testes da API
```

## Pré-requisitos

- JDK 21
- Docker e Docker Compose
- Maven **não** é necessário: o projeto inclui o Maven Wrapper (`mvnw` / `mvnw.cmd`)

## Build

```bash
# Linux / macOS / Git Bash
./mvnw validate

# Windows (PowerShell / CMD)
.\mvnw.cmd validate
```

## Execução local

1. Suba a infraestrutura (PostgreSQL, RabbitMQ e MailHog):

   ```bash
   docker compose up -d
   ```

2. Rode o serviço de agendamento (perfil `local`, porta 8081):

   ```bash
   ./mvnw spring-boot:run -pl agendamento-service      # Windows: .\mvnw.cmd spring-boot:run -pl agendamento-service
   ```

3. Confira a saúde do serviço em `http://localhost:8081/actuator/health` (deve responder `{"status":"UP"}`).

Na primeira execução, o Flyway cria as tabelas e os usuários iniciais no banco `hospital_db`.

A documentação interativa da API (Swagger UI) fica em `http://localhost:8081/swagger-ui.html`. Para testar por lá, faça o login, copie o `accessToken` e cole em **Authorize → bearerAuth**.

A collection do Postman está em `postman/agendamento.postman_collection.json`. Importe no Postman e rode em ordem (ou pelo Collection Runner): os logins salvam os tokens e a criação de consulta salva o id usado nas requisições seguintes.

## Usuários de seed

Usuários criados automaticamente para desenvolvimento e testes. O login é o e-mail. As senhas ficam no banco apenas como hash BCrypt.

| Perfil | Nome | E-mail (login) | Senha |
|---|---|---|---|
| MEDICO | Dra. Carla Mendes | `medico@hospital.com` | `medico123` |
| ENFERMEIRO | Enf. Bruno Lima | `enfermeiro@hospital.com` | `enfermeiro123` |
| PACIENTE | Ana Souza | `ana.paciente@hospital.com` | `paciente123` |
| PACIENTE | João Pereira | `joao.paciente@hospital.com` | `paciente123` |

> Senhas apenas para ambiente de desenvolvimento.

## Autenticação

O login usa **HTTP Basic** e devolve um **JWT**, que é usado em todas as demais rotas.

1. Login com e-mail e senha:

   ```bash
   curl -u medico@hospital.com:medico123 -X POST http://localhost:8081/auth/login
   ```

   Resposta:

   ```json
   { "accessToken": "eyJhbGciOiJSUzI1NiJ9...", "tokenType": "Bearer", "expiresIn": 3600 }
   ```

2. Demais requisições, com o token no header:

   ```bash
   curl -H "Authorization: Bearer <accessToken>" http://localhost:8081/...
   ```

O token é assinado com **RS256** e traz os claims `iss`, `sub` (e-mail), `usuarioId`, `roles`, `iat` e `exp`. Os erros de autenticação (401) e de permissão (403) seguem o formato ProblemDetail (`application/problem+json`).

### Chaves RSA

O `agendamento-service` assina o token com a chave privada; os demais serviços só validam com a chave pública.
As chaves em `agendamento-service/src/main/resources/keys/` são **apenas de desenvolvimento**. Para gerar um par novo:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
openssl rsa -in jwt-private.pem -pubout -out jwt-public.pem
```

Para usar chaves externas, defina as variáveis `JWT_PRIVATE_KEY` e `JWT_PUBLIC_KEY` (por exemplo, `file:/caminho/jwt-private.pem`).

## Eventos de consulta (RabbitMQ)

Toda mudança em uma consulta gera um evento `ConsultaEvent` (JSON) na exchange `consultas.exchange` (tipo topic, durável). O evento só é publicado **depois do commit** da transação, e o agendamento espera a confirmação do broker (publisher confirms).

| Ação | Routing key | Observação |
|---|---|---|
| Criar consulta | `consulta.criada` | |
| Alterar consulta | `consulta.atualizada` | |
| Cancelar consulta | `consulta.cancelada` | |
| Registrar prontuário | `consulta.prontuario.atualizado` | Único evento com o prontuário (dado clínico) |

Campos do evento: `eventId`, `tipo`, `consultaId`, `versao`, `pacienteId`, `pacienteNome`, `pacienteEmail`, `medicoId`, `medicoNome`, `dataHora`, `status`, `prontuario` e `ocorridoEm`.

### Como ver os eventos no painel do RabbitMQ

1. Abra `http://localhost:15672` (usuário `hospital`, senha `hospital`).
2. Em **Queues and Streams → Add a new queue**, crie a fila `teste.consultas`.
3. Abra a fila e, em **Bindings**, ligue-a à exchange `consultas.exchange` com a routing key `consulta.#` (recebe todos os eventos).
4. Crie uma consulta pela API (Postman ou Swagger).
5. Na fila, em **Get messages → Get Message(s)**, veja o JSON do evento com o `eventId`.

## Resiliência

O agendamento usa o Resilience4j para continuar funcionando mesmo com o RabbitMQ fora do ar.

| Mecanismo | Onde | Configuração padrão |
|---|---|---|
| Retry | Publicação de eventos | 3 tentativas, 300 ms entre elas |
| Circuit breaker `rabbitmq` | Publicação de eventos | Abre com 50% de falhas (janela de 5 chamadas, mínimo 3) e fica aberto por 20 s |
| Fallback | Publicação de eventos | Grava o evento na tabela `evento_pendente` |
| Reenvio agendado | Job `ReenvioEventosJob` | A cada 10 s (`EVENTOS_REENVIO_INTERVALO`), lotes de 50 |
| Rate limiter `login` | `POST /auth/login` | 10 tentativas por segundo (`LOGIN_LIMITE_POR_SEGUNDO`); acima disso, `429` com `Retry-After` |

Fluxo quando o broker cai:

1. A consulta é gravada normalmente e a API responde `201`.
2. A publicação falha, o retry esgota e o evento vai para `evento_pendente` (sem perder o `eventId`).
3. O circuito abre e as próximas publicações vão direto para a tabela, sem esperar timeout.
4. Quando o RabbitMQ volta, o job reenvia os pendentes em ordem de criação e apaga cada um após a confirmação do broker.

O estado dos circuitos, retries e rate limiters fica em `/actuator/circuitbreakers`, `/actuator/retries` e `/actuator/ratelimiters` (exigem token JWT).

### Como testar

```bash
docker compose stop rabbitmq       # derruba o broker
# crie uma consulta pela API: responde 201 e o evento fica em evento_pendente
# GET /actuator/circuitbreakers mostra o circuito "rabbitmq" em OPEN
docker compose start rabbitmq      # em até ~30 s o job reenvia e a tabela fica vazia
```
