# 🚀 Pump.fun Sniper Platform

<div align="center">

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3.4-4FC08D.svg)](https://vuejs.org/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.2-3178C6.svg)](https://www.typescriptlang.org/)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**A real-time Solana token monitoring and trading platform for Pump.fun**

[English](#features) | [中文](#中文说明)

</div>

---

## 🌟 Features

- **Real-time Token Monitoring** - WebSocket-based live tracking of new tokens on Pump.fun
- **Multi-layer Risk Filtering** - On-chain, off-chain, and strategy-based risk assessment
- **Smart Trading Strategies** - Auto take-profit, stop-loss, and trailing stop
- **Mock Trading System** - Paper trading with simulated balance for strategy testing
- **Beautiful Dashboard** - Vue3 + Ant Design powered real-time analytics

## 🎯 Key Capabilities

### Token Analysis
- Creator history & rug detection
- Liquidity analysis (bonding curve)
- Transfer fee & honeypot detection
- Holder distribution analysis
- Social media verification (Twitter, Telegram, Discord)

### Trading Features
- Automated buy/sell execution
- Position monitoring with P&L tracking
- Trend-based dynamic take-profit
- Compound trading mode
- Real-time K-line charts

### Risk Assessment
| Module | Indicators | Action |
|--------|-----------|--------|
| On-chain | Creator rug history, liquidity, transfer fee, sell restrictions | Reject on anomaly |
| Off-chain | Social links, metadata, holder concentration | Add risk score |
| Strategy | Min liquidity, max supply, fee threshold | Pro-level filtering |

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Vue3 Frontend (Vite)                      │
│  ┌─────────────┐ ┌─────────────┐ ┌─────────────────────────┐│
│  │  Dashboard  │ │   Trading   │ │    Analysis Charts      ││
│  └─────────────┘ └─────────────┘ └─────────────────────────┘│
└─────────────────────────┬───────────────────────────────────┘
                          │ REST API / WebSocket
┌─────────────────────────▼───────────────────────────────────┐
│                 Spring Boot Backend                          │
│  ┌─────────────┐ ┌─────────────┐ ┌─────────────────────────┐│
│  │  WebSocket  │ │   Filter    │ │    Trade Service        ││
│  │  Listener   │ │   Chain     │ │    (Mock/OKX)           ││
│  └─────────────┘ └─────────────┘ └─────────────────────────┘│
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│  ┌─────────────┐ ┌─────────────┐ ┌─────────────────────────┐│
│  │  Pump.fun   │ │   Solana    │ │       MySQL             ││
│  │  WebSocket  │ │     RPC     │ │      Database           ││
│  └─────────────┘ └─────────────┘ └─────────────────────────┘│
└─────────────────────────────────────────────────────────────┘
```

## 🚀 Quick Start

### Prerequisites

- Java 21+
- Node.js 18+
- MySQL 8.0+
- Maven 3.8+

### Backend Setup

```bash
# Clone the repository
git clone https://github.com/yourusername/pump-fun-sniper.git
cd pump-fun-sniper

# Configure database (copy and modify)
cp src/main/resources/application-example.yml src/main/resources/application-local.yml

# Build and run
mvn clean compile
mvn spring-boot:run
```

### Frontend Setup

```bash
cd frontend
npm install
npm run dev
```

### Access Dashboard

Open `http://localhost:5173` in your browser.

## ⚙️ Configuration

Key configurations in `application.yml`:

```yaml
sniper:
  rpc-url: https://api.mainnet-beta.solana.com
  max-risk-score: 75
  enable-advanced-filter: true

trade:
  current-platform: MOCK  # MOCK / OKX
  mock:
    initial-balance: "100"
```

> ⚠️ **Security Note**: Use environment variables for sensitive data like API keys.

## 📡 API Reference

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/tokens` | GET | Get filtered token list |
| `/api/tokens/page` | GET | Paginated token history |
| `/api/trade/buy` | POST | Execute buy order |
| `/api/trade/sell` | POST | Execute sell order |
| `/api/trade/positions` | GET | Get all positions |
| `/api/trade/history` | GET | Get trade history |

Full API documentation available at `/swagger-ui.html` when running.

## 🛠️ Tech Stack

### Backend
- **Framework**: Spring Boot 2.7
- **Language**: Java 21
- **Database**: MySQL + MyBatis Plus
- **HTTP Client**: OkHttp
- **WebSocket**: Java-WebSocket
- **API Doc**: SpringDoc OpenAPI

### Frontend
- **Framework**: Vue 3.4 + TypeScript
- **Build Tool**: Vite 5
- **UI Library**: Ant Design Vue 4
- **Charts**: AntV G2Plot, Lightweight Charts
- **State**: Reactive Store
- **HTTP**: Axios

## 📊 Screenshots

<details>
<summary>Click to expand</summary>

### Dashboard
Real-time token monitoring with risk indicators.

### Trading Panel
Position management with P&L tracking.

### Analysis
Trade history and performance analytics.

</details>

## 🗺️ Roadmap

- [x] Real-time token monitoring
- [x] Multi-layer risk filtering
- [x] Mock trading system
- [x] Position monitoring
- [ ] Telegram/Discord notifications
- [ ] Advanced charting tools
- [ ] Multi-exchange support
- [ ] Mobile responsive design

## 🤝 Contributing

Contributions are welcome! Please read our [Contributing Guide](CONTRIBUTING.md) first.

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## ⚠️ Disclaimer

**This project is for educational and research purposes only.** 

- Not financial advice
- Use at your own risk
- Always do your own research (DYOR)
- The developers are not responsible for any financial losses

## 🙏 Acknowledgments

- [Pump.fun](https://pump.fun) for the trading platform
- [Solana](https://solana.com) blockchain
- Open source community

---

<div align="center">

**⭐ Star this repo if you find it helpful!**

Made with ❤️ by the community

</div>

---

## 中文说明

### 简介

Pump.fun Sniper 是一个功能完整的 Solana 新币监控和交易平台，帮助用户实时发现、分析和交易 Pump.fun 上的新代币。

### 主要功能

- **实时监控** - 通过 WebSocket 实时监听 Pump.fun 新币
- **风险过滤** - 多层过滤器自动识别高风险代币
- **模拟交易** - 支持模拟盘测试交易策略
- **自动策略** - 智能止盈止损、追踪止盈
- **数据分析** - 交易历史分析、收益统计

### 技术特点

- 基于 Spring Boot + Vue3 的全栈架构
- 责任链模式的过滤器设计
- WebSocket 实时数据推送
- MyBatis Plus 数据持久化

### 安装使用

详见上方英文文档的 Quick Start 部分。

### 免责声明

本项目仅供技术研究与学习使用，使用者需自行承担链上交易风险。请保持良好的风控意识。
