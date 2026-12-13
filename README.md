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
