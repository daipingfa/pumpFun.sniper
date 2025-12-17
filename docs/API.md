# API Documentation

## Base URL

```
http://localhost:8080/api
```

## Authentication

Currently no authentication required for local development.

## Endpoints

### Token APIs

#### Get Real-time Tokens
```http
GET /tokens
```
Returns tokens currently in memory cache.

#### Get Token Page
```http
GET /tokens/page?current=1&size=10&keyword=&searchType=all
```
Paginated query of filtered tokens from database.

#### Search Tokens
```http
GET /tokens/search?keyword=pump
```
Search tokens by name, symbol, mint, or creator.

#### Get Token by Mint
```http
GET /tokens/{mint}
```
Get single token details by contract address.

---

### Trade APIs

#### Buy Token
```http
POST /trade/buy?tokenMint=xxx&solAmount=0.1
```
Execute a buy order.

#### Sell Token
```http
POST /trade/sell?tokenMint=xxx&tokenAmount=1000
```
Execute a sell order. If `tokenAmount` is omitted, sells all.

#### Get Positions
```http
GET /trade/positions
```
Get all current positions.

#### Get Balance
```http
GET /trade/balance
```
Get current account balance.

#### Get Trade History
```http
GET /trade/history?limit=50&tradeType=ALL&profitFilter=0
```
Query trade history.

---

### Strategy APIs

#### Get Strategy Config
```http
GET /trade/strategy
```
Get current trading strategy configuration.

#### Update Strategy Config
```http
POST /trade/strategy
Content-Type: application/json

{
  "enabled": true,
  "tradeAmount": "0.1",
  "takeProfitPercent": 50,
  "stopLossPercent": -30
}
```

---

## WebSocket

### Positions Update
```
Topic: /topic/positions
```
Real-time position updates.

### K-line Data
```
Topic: /topic/kline
```
Real-time K-line/candlestick data.

---

## Swagger UI

Full interactive API documentation available at:
```
http://localhost:8080/swagger-ui.html
```

