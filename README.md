# Vesper

**Vesper** is an intelligent AI companion mod for Minecraft Java Edition (1.21.1 / Fabric), powered by local Large Language Models via Ollama.

---

## Documentation

-  [**Architectural Decisions Record (DECISIONS.md)**](DECISIONS.md) — All design and technical decisions taken for the mod, along with their rationale.
-  [**Architecture Specification (ARCHITECTURE.md)**](ARCHITECTURE.md) — Live system architecture, concurrency model, and component layout (kept updated at all times).
-  [**Master Development Plans (PLANS.md)**](PLANS.md) — Detailed phase-by-phase roadmap and execution plan.

---

## Quick Start (Windows)

### Prerequisites
- **Minecraft**: Java Edition 1.21.1
- **Java**: JDK 21 LTS (e.g. Eclipse Temurin 21)
- **Local AI**: [Ollama](https://ollama.com/) running locally (`http://localhost:11434`)

### Build
```powershell
.\gradlew.bat clean build
```

### Run Minecraft Development Client
```powershell
.\gradlew.bat runClient
```
