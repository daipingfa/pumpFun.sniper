# Contributing to Pump.fun Sniper

First off, thank you for considering contributing to Pump.fun Sniper! 🎉

## Code of Conduct

By participating in this project, you agree to maintain a respectful and inclusive environment.

## How Can I Contribute?

### Reporting Bugs

Before creating bug reports, please check existing issues. When creating a bug report, include:

- **Clear title** describing the issue
- **Steps to reproduce** the problem
- **Expected behavior** vs actual behavior
- **Screenshots** if applicable
- **Environment details** (OS, Java version, Node version)

### Suggesting Features

Feature requests are welcome! Please provide:

- **Clear description** of the feature
- **Use case** explaining why it's needed
- **Possible implementation** if you have ideas

### Pull Requests

1. **Fork** the repository
2. **Create a branch** from `main`:
   ```bash
   git checkout -b feature/your-feature-name
   ```
3. **Make your changes** following our coding standards
4. **Test** your changes thoroughly
5. **Commit** with clear messages:
   ```bash
   git commit -m "feat: add new filtering option"
   ```
6. **Push** to your fork
7. **Open a Pull Request**

## Development Setup

### Backend (Java)

```bash
# Requirements: Java 21+, Maven 3.8+
mvn clean compile
mvn spring-boot:run
```

### Frontend (Vue)

```bash
# Requirements: Node.js 18+
cd frontend
npm install
npm run dev
```

## Coding Standards

### Java

- Follow standard Java naming conventions
- Use meaningful variable and method names
- Add JavaDoc for public methods
- Keep methods focused and small

### TypeScript/Vue

- Use TypeScript for type safety
- Follow Vue 3 Composition API patterns
- Use meaningful component names
- Keep components focused

### Commits

We use conventional commits:

- `feat:` New feature
- `fix:` Bug fix
- `docs:` Documentation
- `style:` Code style (formatting)
- `refactor:` Code refactoring
- `test:` Adding tests
- `chore:` Maintenance tasks

## Project Structure

```
├── src/main/java/com/pump/
│   ├── api/          # REST Controllers
│   ├── common/       # Shared utilities
│   ├── config/       # Configuration
│   ├── entity/       # Database entities
│   ├── listener/     # WebSocket listeners
│   ├── mapper/       # MyBatis mappers
│   ├── service/      # Business logic
│   ├── trade/        # Trading services
│   └── websocket/    # WebSocket handlers
├── frontend/src/
│   ├── api/          # API clients
│   ├── components/   # Vue components
│   ├── views/        # Page views
│   └── router/       # Vue Router
```

## Questions?

Feel free to open an issue for any questions!

Thank you for contributing! 🚀

