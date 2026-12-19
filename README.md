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
