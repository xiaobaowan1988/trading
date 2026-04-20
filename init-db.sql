-- Create databases
CREATE DATABASE IF NOT EXISTS trading_orders CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS trading_clearing CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Grant privileges
GRANT ALL PRIVILEGES ON trading_orders.* TO 'exchange'@'%';
GRANT ALL PRIVILEGES ON trading_clearing.* TO 'exchange'@'%';
FLUSH PRIVILEGES;

-- Orders table
USE trading_orders;
CREATE TABLE IF NOT EXISTS orders (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    type VARCHAR(10) NOT NULL COMMENT 'LIMIT or MARKET',
    direction VARCHAR(10) NOT NULL COMMENT 'BUY or SELL',
    price DECIMAL(18, 6) NOT NULL DEFAULT 0,
    quantity DECIMAL(18, 6) NOT NULL,
    filled_quantity DECIMAL(18, 6) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    INDEX idx_user_id (user_id),
    INDEX idx_status (status),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Assets table
USE trading_clearing;
CREATE TABLE IF NOT EXISTS assets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    asset_code VARCHAR(20) NOT NULL COMMENT 'e.g. USD, AAPL',
    available DECIMAL(18, 6) NOT NULL DEFAULT 0,
    frozen DECIMAL(18, 6) NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_user_asset (user_id, asset_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS asset_transfers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    transfer_type VARCHAR(20) NOT NULL COMMENT 'DEPOSIT, WITHDRAW, FREEZE, UNFREEZE, TRADE_BUY, TRADE_SELL',
    user_id BIGINT NOT NULL,
    asset_code VARCHAR(20) NOT NULL,
    amount DECIMAL(18, 6) NOT NULL,
    ref_id VARCHAR(36) COMMENT 'order_id or trade_id',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_user_id (user_id),
    INDEX idx_ref_id (ref_id),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Seed test users with assets (user_id 1001, 1002)
INSERT IGNORE INTO assets (user_id, asset_code, available, frozen) VALUES
(1001, 'USD', 1000000.000000, 0),
(1001, 'AAPL', 10000.000000, 0),
(1002, 'USD', 1000000.000000, 0),
(1002, 'AAPL', 10000.000000, 0);
