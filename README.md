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

3. Em outro terminal, rode o serviço de notificações (porta 8082):

   ```bash
   ./mvnw spring-boot:run -pl notificacao-service      # Windows: .\mvnw.cmd spring-boot:run -pl notificacao-service
   ```

4. Em outro terminal, rode o serviço de histórico (porta 8083):

   ```bash
   ./mvnw spring-boot:run -pl historico-service      # Windows: .\mvnw.cmd spring-boot:run -pl historico-service
   ```

5. Confira a saúde dos serviços em `http://localhost:8081/actuator/health`, `http://localhost:8082/actuator/health` e `http://localhost:8083/actuator/health` (devem responder `{"status":"UP"}`).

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

## Notificações (notificacao-service)

O serviço de notificações consome a fila `notificacao.consulta.queue`, grava cada aviso na tabela `notificacao` e envia um e-mail ao paciente.

| Evento | Routing key | E-mail enviado |
|---|---|---|
| Consulta criada | `consulta.criada` | "Consulta agendada" |
| Consulta alterada | `consulta.atualizada` | "Consulta alterada" (com o novo horário) |
| Consulta cancelada | `consulta.cancelada` | "Consulta cancelada" |

A fila **não** é ligada a `consulta.prontuario.atualizado`: o serviço de notificações nunca recebe dado clínico (LGPD).

Garantias do consumer:

- **Idempotência:** o `eventId` é único na tabela `notificacao`. Se a mesma mensagem chegar duas vezes, a segunda é confirmada e ignorada, sem novo e-mail.
- **Retry com backoff:** se o banco ou o SMTP falharem, o consumer tenta de novo até 3 vezes (espera de 1 s e depois 2 s).
- **DLQ:** depois das 3 tentativas, ou na hora quando a mensagem é inválida (JSON quebrado ou sem dados obrigatórios), ela vai para `notificacao.consulta.queue.dlq`, onde fica guardada para análise.

### Como validar

1. **E-mail:** com os dois serviços rodando, crie uma consulta (Postman ou Swagger) e abra o MailHog em `http://localhost:8025`. O e-mail "Consulta agendada" aparece para o paciente.
2. **Idempotência:** no painel do RabbitMQ (`http://localhost:15672`), abra a exchange `consultas.exchange` e, em **Publish message**, publique duas vezes o mesmo JSON de evento (mesmo `eventId`) com a routing key `consulta.cancelada` e a propriedade `content_type = application/json`. Só um registro é criado em `notificacao` e só um e-mail chega ao MailHog.
3. **DLQ:** publique na mesma exchange, com a routing key `consulta.criada`, um texto que não seja JSON (por exemplo `{isto nao e json`). Em **Queues → notificacao.consulta.queue.dlq → Get messages** a mensagem aparece, com o motivo `rejected` no cabeçalho `x-death`.

### Lembrete automático (24 h antes)

Além do aviso imediato, o paciente recebe um e-mail "Lembrete de consulta" 24 h antes do horário.

- Cada consulta tem um registro na tabela `lembrete`. A criação o programa (`PENDENTE`), a edição com novo horário o reprograma (volta a `PENDENTE`, mesmo que o lembrete do horário antigo já tenha saído) e o cancelamento o invalida (`CANCELADO`).
- O job `LembreteScheduler` roda conforme o cron e envia os lembretes pendentes das consultas das próximas 24 h. Depois de enviado, o lembrete fica `ENVIADO` e não se repete.
- Eventos que chegam fora de ordem são descartados pela `versao` da consulta.
- O lembrete também é gravado em `notificacao`, com o tipo `LEMBRETE`.

| Variável | Padrão | Uso |
|---|---|---|
| `LEMBRETES_CRON` | `0 */5 * * * *` (a cada 5 min) | Frequência do job (cron do Spring, com segundos) |
| `LEMBRETES_ANTECEDENCIA` | `24h` | Antecedência do lembrete |
| `LEMBRETES_ZONA` | `America/Sao_Paulo` | Fuso do hospital, usado para calcular a janela |

**Como validar com um cron curto:**

```bash
# Linux / macOS / Git Bash
LEMBRETES_CRON="*/30 * * * * *" ./mvnw spring-boot:run -pl notificacao-service
# Windows (PowerShell)
$env:LEMBRETES_CRON="*/30 * * * * *"; .\mvnw.cmd spring-boot:run -pl notificacao-service
```

1. Crie uma consulta para daqui a 2 horas.
2. Em até 30 s, o e-mail "Lembrete de consulta" chega ao MailHog (`http://localhost:8025`).
3. Espere mais 30 s: nenhum novo lembrete é enviado para essa consulta.
4. Crie outra consulta para daqui a 3 horas e cancele-a: o lembrete fica `CANCELADO` e não é enviado.

### Minhas notificações (API)

`GET http://localhost:8082/notificacoes/minhas` lista as notificações (avisos e lembretes) do usuário autenticado, da mais recente para a mais antiga.

- O notificacao-service é um **Resource Server**: não faz login. Ele aceita o mesmo token JWT emitido por `POST /auth/login` no agendamento e confere a assinatura com a chave pública (`JWT_PUBLIC_KEY`, padrão `classpath:keys/jwt-public.pem`).
- O usuário vem do próprio token (claim `usuarioId`), então ninguém consegue ver as notificações de outra pessoa.
- Sem token, ou com um token inválido ou expirado, a resposta é `401` no formato ProblemDetail.

```bash
TOKEN=$(curl -s -X POST -u ana.paciente@hospital.com:paciente123 http://localhost:8081/auth/login | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/notificacoes/minhas
```

## Histórico (historico-service)

O serviço de histórico mantém uma **base de leitura** própria, a tabela `consulta_historico`, montada só a partir dos eventos. Ele nunca lê as tabelas do agendamento.

- **Fila:** `historico.consulta.queue`, ligada a `consulta.#`. Recebe todos os eventos, inclusive `consulta.prontuario.atualizado`, que só o histórico usa. Tem a DLQ `historico.consulta.queue.dlq`.
- **Upsert por `consultaId`:** o primeiro evento de uma consulta cria a linha e os seguintes a atualizam.
- **Regra de ordem:** o agendamento incrementa a `versao` da consulta a cada mudança. Um evento só é aplicado se a versão dele for maior que a salva. Assim, um evento atrasado não sobrescreve o estado atual, e um evento repetido não muda nada (idempotência).
- **Prontuário:** só é atualizado pelo evento `PRONTUARIO_ATUALIZADO`, com controle de versão próprio (`prontuario_versao`). Uma edição posterior, que não traz prontuário, não o apaga.
- **Retry e DLQ:** iguais aos da notificação: 3 tentativas com backoff para falhas passageiras, e mensagens inválidas vão direto para a DLQ.

### Como validar

1. Com o agendamento e o histórico rodando, crie uma consulta e confira:

   ```bash
   docker exec hospital-postgres psql -U hospital -d hospital_db \
     -c "select consulta_id, paciente_nome, data_hora, status, versao, prontuario from consulta_historico order by consulta_id desc limit 5"
   ```

   A consulta aparece com `versao = 0`.
2. Altere o horário (`PUT /consultas/{id}`): a linha passa a ter o novo horário e `versao = 1`.
3. Registre o prontuário (`PATCH /consultas/{id}/prontuario`): a coluna `prontuario` é preenchida e `versao = 2`.
4. **Evento atrasado:** no painel do RabbitMQ (`http://localhost:15672`), publique na exchange `consultas.exchange`, com a routing key `consulta.criada` e `content_type = application/json`, um evento dessa consulta com `"versao": 0` e o horário antigo. A linha não muda e o log do histórico mostra "é antigo ou repetido; histórico mantido na versão 2".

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
