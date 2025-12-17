-- ============================================================
-- Pump.fun Sniper Database Schema
-- Version: 1.0.0
-- ============================================================

-- Create database
CREATE DATABASE IF NOT EXISTS `pump_sniper` 
DEFAULT CHARACTER SET utf8mb4 
COLLATE utf8mb4_unicode_ci;

USE `pump_sniper`;

-- ============================================================
-- Token Tables
-- ============================================================

-- Filtered tokens table (tokens that passed risk assessment)
CREATE TABLE IF NOT EXISTS `token` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `mint` VARCHAR(255) NOT NULL COMMENT 'Token contract address (Mint)',
    `name` VARCHAR(255) DEFAULT NULL COMMENT 'Token name',
    `symbol` VARCHAR(50) DEFAULT NULL COMMENT 'Token symbol',
    `creator` VARCHAR(255) DEFAULT NULL COMMENT 'Creator address',
    `signature` VARCHAR(255) DEFAULT NULL COMMENT 'Transaction signature',
    `decimals` INT(11) DEFAULT NULL COMMENT 'Token decimals',
    `total_supply` BIGINT(20) DEFAULT NULL COMMENT 'Total supply',
    `token_timestamp` BIGINT(20) DEFAULT NULL COMMENT 'Creation timestamp (seconds)',
    `initial_buy` DECIMAL(20, 8) DEFAULT NULL COMMENT 'Initial buy amount (SOL)',
    `sol_amount` DECIMAL(20, 8) DEFAULT NULL COMMENT 'SOL amount',
    `bonding_curve_key` VARCHAR(255) DEFAULT NULL COMMENT 'Bonding Curve Key',
    `v_tokens_in_bonding_curve` DECIMAL(30, 8) DEFAULT NULL COMMENT 'Tokens in bonding curve',
    `v_sol_in_bonding_curve` DECIMAL(20, 8) DEFAULT NULL COMMENT 'SOL in bonding curve',
    `market_cap_sol` DECIMAL(20, 8) DEFAULT NULL COMMENT 'Market cap (SOL)',
    `uri` TEXT DEFAULT NULL COMMENT 'Metadata URI',
    `is_mayhem_mode` TINYINT(1) DEFAULT 0 COMMENT 'Is Mayhem mode',
    `pool` VARCHAR(50) DEFAULT NULL COMMENT 'Pool type',
    
    -- Risk assessment fields
    `base_risk_score` INT(11) DEFAULT NULL COMMENT 'Base risk score',
    `on_chain_risk_score` INT(11) DEFAULT NULL COMMENT 'On-chain risk score',
    `off_chain_risk_score` INT(11) DEFAULT NULL COMMENT 'Off-chain risk score',
    `strategy_risk_score` INT(11) DEFAULT NULL COMMENT 'Strategy risk score',
    `final_risk_score` INT(11) NOT NULL DEFAULT 0 COMMENT 'Final risk score',
    `initial_liquidity` DECIMAL(20, 8) DEFAULT NULL COMMENT 'Initial liquidity (SOL)',
    `sell_restricted` TINYINT(1) DEFAULT 0 COMMENT 'Has sell restriction',
    `transfer_fee_detected` TINYINT(1) DEFAULT 0 COMMENT 'Transfer fee detected',
    `transfer_fee_percent` DECIMAL(10, 4) DEFAULT 0.0000 COMMENT 'Transfer fee percent',
    `creator_tokens_created` INT(11) DEFAULT NULL COMMENT 'Tokens created by creator',
    `creator_rug_count` INT(11) DEFAULT 0 COMMENT 'Creator rug count',
    
    -- Social check fields
    `social_check_passed` TINYINT(1) DEFAULT 0 COMMENT 'Social check passed',
    `has_twitter` TINYINT(1) DEFAULT 0 COMMENT 'Has Twitter',
    `has_telegram` TINYINT(1) DEFAULT 0 COMMENT 'Has Telegram',
    `has_discord` TINYINT(1) DEFAULT 0 COMMENT 'Has Discord',
    `has_website` TINYINT(1) DEFAULT 0 COMMENT 'Has Website',
    `twitter_url` VARCHAR(255) DEFAULT NULL COMMENT 'Twitter URL',
    `telegram_url` VARCHAR(255) DEFAULT NULL COMMENT 'Telegram URL',
    `discord_url` VARCHAR(255) DEFAULT NULL COMMENT 'Discord URL',
    `website_url` VARCHAR(500) DEFAULT NULL COMMENT 'Website URL',
    
    -- Holder distribution
    `holder_distribution_passed` TINYINT(1) DEFAULT 0 COMMENT 'Holder distribution check passed',
    `holder_top1_percent` DECIMAL(10, 2) DEFAULT NULL COMMENT 'Top1 holder percent',
    `holder_top10_percent` DECIMAL(10, 2) DEFAULT NULL COMMENT 'Top10 holders percent',
    
    -- Analysis results
    `warnings` TEXT DEFAULT NULL COMMENT 'Warnings (JSON array)',
    `errors` TEXT DEFAULT NULL COMMENT 'Errors (JSON array)',
    `detected_at` VARCHAR(100) DEFAULT NULL COMMENT 'Detection time (ISO 8601)',
    
    -- Common fields
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated at',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Soft delete flag',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mint` (`mint`(44)),
    KEY `idx_name` (`name`(100)),
    KEY `idx_symbol` (`symbol`),
    KEY `idx_creator` (`creator`(44)),
    KEY `idx_final_risk_score` (`final_risk_score`),
    KEY `idx_create_time` (`create_time`),
    KEY `idx_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Filtered tokens table';

-- All tokens table (including rejected ones)
CREATE TABLE IF NOT EXISTS `all_token` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `mint` VARCHAR(255) NOT NULL COMMENT 'Token contract address (Mint)',
    `name` VARCHAR(255) DEFAULT NULL COMMENT 'Token name',
    `symbol` VARCHAR(50) DEFAULT NULL COMMENT 'Token symbol',
    `creator` VARCHAR(255) DEFAULT NULL COMMENT 'Creator address',
    `signature` VARCHAR(255) DEFAULT NULL COMMENT 'Transaction signature',
    `tx_type` VARCHAR(50) DEFAULT NULL COMMENT 'Transaction type',
    `trader_public_key` VARCHAR(255) DEFAULT NULL COMMENT 'Trader public key',
    `decimals` INT(11) DEFAULT NULL COMMENT 'Token decimals',
    `initial_buy` DECIMAL(20, 8) DEFAULT NULL COMMENT 'Initial buy amount (SOL)',
    `sol_amount` DECIMAL(20, 8) DEFAULT NULL COMMENT 'SOL amount',
    `bonding_curve_key` VARCHAR(255) DEFAULT NULL COMMENT 'Bonding Curve Key',
    `v_tokens_in_bonding_curve` DECIMAL(30, 8) DEFAULT NULL COMMENT 'Tokens in bonding curve',
    `v_sol_in_bonding_curve` DECIMAL(20, 8) DEFAULT NULL COMMENT 'SOL in bonding curve',
    `market_cap_sol` DECIMAL(20, 8) DEFAULT NULL COMMENT 'Market cap (SOL)',
    `buying_power` DECIMAL(20, 8) DEFAULT NULL COMMENT 'Buying power',
    `curve_status` VARCHAR(50) DEFAULT NULL COMMENT 'Curve status',
    `uri` TEXT DEFAULT NULL COMMENT 'Metadata URI',
    `is_mayhem_mode` TINYINT(1) DEFAULT 0 COMMENT 'Is Mayhem mode',
    `pool` VARCHAR(50) DEFAULT NULL COMMENT 'Pool type',
    `token_timestamp` BIGINT(20) DEFAULT NULL COMMENT 'Creation timestamp (seconds)',
    `passed_filter` TINYINT(1) DEFAULT 0 COMMENT 'Passed filter',
    `filter_risk_score` INT(11) DEFAULT NULL COMMENT 'Filter risk score',
    `filter_reject_reason` TEXT DEFAULT NULL COMMENT 'Filter reject reason',
    
    -- Common fields
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated at',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Soft delete flag',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mint` (`mint`(44)),
    KEY `idx_name` (`name`(100)),
    KEY `idx_symbol` (`symbol`),
    KEY `idx_creator` (`creator`(44)),
    KEY `idx_passed_filter` (`passed_filter`),
    KEY `idx_create_time` (`create_time`),
    KEY `idx_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='All tokens table';

-- ============================================================
-- Trading Tables
-- ============================================================

-- Trade orders table
CREATE TABLE IF NOT EXISTS `trade_order` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `order_id` VARCHAR(100) NOT NULL COMMENT 'Order ID',
    `batch_id` BIGINT(20) DEFAULT NULL COMMENT 'Test session batch ID',
    `token_mint` VARCHAR(255) NOT NULL COMMENT 'Token contract address',
    `token_symbol` VARCHAR(50) DEFAULT NULL COMMENT 'Token symbol',
    `trade_type` VARCHAR(10) NOT NULL COMMENT 'Trade type (BUY/SELL)',
    `amount` DECIMAL(30, 9) NOT NULL COMMENT 'Trade amount',
    `price` DECIMAL(20, 9) NOT NULL COMMENT 'Execution price',
    `total_cost` DECIMAL(20, 9) NOT NULL COMMENT 'Total cost/revenue',
    `fee` DECIMAL(20, 9) DEFAULT 0 COMMENT 'Fee',
    `platform` VARCHAR(20) NOT NULL COMMENT 'Platform (MOCK/OKX/BINANCE)',
    `balance_after` DECIMAL(20, 9) DEFAULT NULL COMMENT 'Balance after trade',
    `profit` DECIMAL(20, 9) DEFAULT NULL COMMENT 'Profit/Loss (SELL only)',
    `profit_percent` DECIMAL(10, 4) DEFAULT NULL COMMENT 'Profit percent (SELL only)',
    `success` TINYINT(1) NOT NULL DEFAULT 1 COMMENT 'Is successful',
    `error_message` TEXT DEFAULT NULL COMMENT 'Error message',
    
    -- Common fields
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated at',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Soft delete flag',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_id` (`order_id`),
    KEY `idx_batch_id` (`batch_id`),
    KEY `idx_token_mint` (`token_mint`(44)),
    KEY `idx_trade_type` (`trade_type`),
    KEY `idx_platform` (`platform`),
    KEY `idx_create_time` (`create_time`),
    KEY `idx_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Trade orders table';

-- Account balance snapshots (for K-line chart)
CREATE TABLE IF NOT EXISTS `account_balance` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `balance` DECIMAL(20, 9) NOT NULL COMMENT 'Balance (SOL)',
    `position_value` DECIMAL(20, 9) DEFAULT 0 COMMENT 'Position value (SOL)',
    `total_assets` DECIMAL(20, 9) NOT NULL COMMENT 'Total assets (SOL)',
    `profit_loss` DECIMAL(20, 9) DEFAULT 0 COMMENT 'Profit/Loss (SOL)',
    `profit_loss_percent` DECIMAL(10, 4) DEFAULT 0 COMMENT 'Profit/Loss percent',
    `snapshot_time` DATETIME NOT NULL COMMENT 'Snapshot time',
    `platform` VARCHAR(20) DEFAULT 'MOCK' COMMENT 'Platform',
    
    -- Common fields
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated at',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Soft delete flag',
    
    PRIMARY KEY (`id`),
    KEY `idx_snapshot_time` (`snapshot_time`),
    KEY `idx_platform` (`platform`),
    KEY `idx_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Account balance snapshots';

-- Mock account table
CREATE TABLE IF NOT EXISTS `mock_account` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `account_name` VARCHAR(50) NOT NULL DEFAULT 'default' COMMENT 'Account name',
    `balance` DECIMAL(20, 9) NOT NULL DEFAULT 100.000000000 COMMENT 'Balance (SOL)',
    
    -- Common fields
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated at',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Soft delete flag',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_account_name` (`account_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Mock account table';

-- Mock position table
CREATE TABLE IF NOT EXISTS `mock_position` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `token_mint` VARCHAR(255) NOT NULL COMMENT 'Token contract address',
    `token_symbol` VARCHAR(50) DEFAULT NULL COMMENT 'Token symbol',
    `amount` DECIMAL(30, 9) NOT NULL DEFAULT 0 COMMENT 'Position amount',
    `avg_price` DECIMAL(20, 9) NOT NULL DEFAULT 0 COMMENT 'Average cost price',
    `total_cost` DECIMAL(20, 9) NOT NULL DEFAULT 0 COMMENT 'Total cost',
    
    -- Common fields
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated at',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Soft delete flag',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_token_mint` (`token_mint`(100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Mock position table';

-- Test session table
CREATE TABLE IF NOT EXISTS `test_session` (
    `id` BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT 'Primary Key',
    `name` VARCHAR(255) DEFAULT NULL COMMENT 'Session name',
    `strategy_config_json` TEXT COMMENT 'Strategy config JSON snapshot',
    `initial_total_assets` DECIMAL(20, 9) DEFAULT NULL COMMENT 'Initial total assets',
    `final_total_assets` DECIMAL(20, 9) DEFAULT NULL COMMENT 'Final total assets',
    `is_active` TINYINT(1) DEFAULT 0 COMMENT 'Is active',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT 'Created at',
    `end_time` DATETIME DEFAULT NULL COMMENT 'End time',
    
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Test session table';
