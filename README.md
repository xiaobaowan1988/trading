# 7x24 证券交易所系统

基于廖雪峰 Java Spring Cloud 教程实现的 7x24 小时运行证券交易所，采用事件驱动微服务架构。

## 架构概览

```
┌─────────────────────────────────────────────────────────────────┐
│                        REST API 客户端                           │
└───────────────────────────┬─────────────────────────────────────┘
                            │ HTTP
                    ┌───────▼───────┐
                    │  order-api    │  :8002
                    │  (订单管理)    │
                    └───┬───────┬───┘
                        │Kafka  │REST (freeze/unfreeze)
                        │       ▼
                        │  ┌───────────────┐
                        │  │clearing-service│  :8003
                        │  │ (资产管理)     │
                        │  └───────┬───────┘
                        │          │Kafka (trade.result)
                ┌───────▼──────────┘
                │  Kafka: order.request
                ▼
        ┌───────────────┐
        │ trading-engine │  :8001
        │ (撮合引擎)     │
        │ 单线程/确定性  │
        └───┬───────────┘
            │ Kafka: trade.result, order.result, cancel.result
            ├────────────────────────────────────┐
            ▼                                    ▼
    ┌───────────────┐                   ┌────────────────┐
    │  market-data  │  :8004            │  push-service  │  :8005
    │  (行情数据)   │                   │  (WebSocket推送)│
    │  K线/Tick     │                   │  实时推送       │
    └───────────────┘                   └────────────────┘
```

## 事件流

```
用户下单 → order-api → [冻结资产] → Kafka(order.request)
         → trading-engine(单线程撮合)
         → 成交 → Kafka(trade.result)
                     ├── clearing-service: 结算资产
                     ├── market-data: 更新K线
                     ├── push-service: 推送WebSocket
                     └── order-api: 更新订单状态
```

## 核心设计原则

1. **事件溯源**: 所有状态变更通过 Kafka 事件驱动，可重放恢复
2. **单线程撮合**: Trading Engine 单线程处理，保证确定性
3. **资产冻结**: 下单前先冻结资产，防止双花
4. **幂等结算**: Clearing Service 通过唯一键防止重复结算
5. **实时推送**: WebSocket 推送撮合结果给客户端

## 技术栈

| 技术 | 版本 | 用途 |
|------|------|------|
| Java | 21 | 主要开发语言 |
| Spring Boot | 3.2.3 | 微服务框架 |
| Apache Kafka | 3.x | 事件流/消息队列 |
| MySQL | 8.0 | 订单/资产持久化 |
| Redis | 7.2 | 序列号生成 |
| WebSocket | - | 实时推送 |
| Docker Compose | - | 基础设施编排 |

## 项目结构

```
trading/
├── common/              # 共享库（事件、枚举、工具）
├── trading-engine/      # 撮合引擎 + 序列号服务 (port: 8001)
├── order-api/           # 订单 REST API (port: 8002)
├── clearing-service/    # 资产管理/清算 (port: 8003)
├── market-data/         # 行情数据/K线 (port: 8004)
├── push-service/        # WebSocket 推送 (port: 8005)
├── docker-compose.yml   # 基础设施 (Kafka, MySQL, Redis)
└── init-db.sql          # 数据库初始化脚本
```

## 快速启动

### 前提条件
- Java 21+
- Maven 3.9+
- Docker & Docker Compose

### 1. 启动基础设施

```bash
docker-compose up -d zookeeper kafka mysql redis
```

### 2. 编译项目

```bash
mvn clean package -DskipTests
```

### 3. 启动微服务（按顺序）

```bash
# 1. 先启动清算服务（order-api 启动时需要调用它）
java -jar clearing-service/target/clearing-service-1.0.0.jar &

# 2. 启动撮合引擎
java -jar trading-engine/target/trading-engine-1.0.0.jar &

# 3. 启动订单API
java -jar order-api/target/order-api-1.0.0.jar &

# 4. 启动行情服务
java -jar market-data/target/market-data-1.0.0.jar &

# 5. 启动推送服务
java -jar push-service/target/push-service-1.0.0.jar &
```

### 或使用 Docker Compose 全量启动

```bash
mvn clean package -DskipTests
docker-compose up --build
```

## API 文档

### Order API (port: 8002)

所有请求需要 `X-User-Id` 请求头。

#### 下单

```http
POST /api/v1/orders
X-User-Id: 1001
Content-Type: application/json

{
  "direction": "BUY",
  "type": "LIMIT",
  "price": "150.00",
  "quantity": "100"
}
```

响应：
```json
{
  "success": true,
  "data": {
    "id": "uuid",
    "userId": 1001,
    "direction": "BUY",
    "type": "LIMIT",
    "price": 150.00,
    "quantity": 100,
    "filledQuantity": 0,
    "status": "PENDING",
    "createdAt": "2024-01-01T10:00:00"
  }
}
```

#### 撤单

```http
DELETE /api/v1/orders/{orderId}
X-User-Id: 1001
```

#### 查询订单

```http
GET /api/v1/orders/{orderId}
X-User-Id: 1001
```

#### 查询订单列表

```http
GET /api/v1/orders?page=0&size=20
X-User-Id: 1001
```

### Clearing Service (port: 8003)

#### 查询用户资产

```http
GET /api/v1/assets/{userId}
```

#### 充值（测试用）

```http
POST /api/v1/assets/deposit
Content-Type: application/json

{
  "userId": 1001,
  "assetCode": "USD",
  "amount": "100000"
}
```

### Market Data (port: 8004)

#### K线数据

```http
GET /api/v1/market/candles?symbol=AAPL&period=1m&limit=100
```

period 可选: `1m`, `5m`, `15m`, `1h`, `4h`, `1d`

#### 最新成交

```http
GET /api/v1/market/ticks?symbol=AAPL&limit=50
```

#### 24小时行情

```http
GET /api/v1/market/ticker?symbol=AAPL
```

### Trading Engine (port: 8001)

#### 查看委托单簿

```http
GET /api/v1/engine/orderbook?levels=20
```

#### 查看引擎状态

```http
GET /api/v1/engine/status
```

### Push Service (port: 8005)

#### WebSocket 连接

```
ws://localhost:8005/ws/v1/market?userId=1001
```

连接后服务端推送格式：

```json
// 成交推送
{"type": "trade", "data": {"tradeId": "T1-2", "price": 150.00, "quantity": 100, ...}}

// 订单更新
{"type": "orderUpdate", "data": {"orderId": "uuid", "status": "FULLY_FILLED", ...}}

// 撤单结果
{"type": "orderUpdate", "data": {"orderId": "uuid", "status": "CANCELLED", ...}}
```

#### 心跳

```json
// 客户端发送
{"action": "ping"}

// 服务端响应
{"type": "pong", "timestamp": 1713600000000}
```

## 测试场景

### 场景1：买卖撮合

```bash
# 用户1001 下卖单：卖 100 股 @ 150
curl -X POST http://localhost:8002/api/v1/orders \
  -H "X-User-Id: 1001" \
  -H "Content-Type: application/json" \
  -d '{"direction":"SELL","type":"LIMIT","price":"150.00","quantity":"100"}'

# 用户1002 下买单：买 100 股 @ 150（成交）
curl -X POST http://localhost:8002/api/v1/orders \
  -H "X-User-Id: 1002" \
  -H "Content-Type: application/json" \
  -d '{"direction":"BUY","type":"LIMIT","price":"150.00","quantity":"100"}'
```

### 场景2：查看委托单簿

```bash
curl http://localhost:8001/api/v1/engine/orderbook
```

### 场景3：查看资产变动

```bash
# 成交前后对比
curl http://localhost:8003/api/v1/assets/1001
curl http://localhost:8003/api/v1/assets/1002
```

## Kafka Topics

| Topic | 生产者 | 消费者 | 说明 |
|-------|--------|--------|------|
| `order.request` | order-api | trading-engine | 下单/撤单请求 |
| `trade.result` | trading-engine | clearing, market-data, push, order-api | 成交结果 |
| `order.result` | trading-engine | order-api, push | 订单状态更新 |
| `cancel.result` | trading-engine | order-api, clearing, push | 撤单结果 |

## 数据库

### trading_orders (order-api 使用)
- `orders`: 订单记录

### trading_clearing (clearing-service 使用)
- `assets`: 用户资产（可用/冻结）
- `asset_transfers`: 资产变动流水

## 预置测试账户

| userId | USD | AAPL |
|--------|-----|------|
| 1001 | 1,000,000 | 10,000 |
| 1002 | 1,000,000 | 10,000 |
