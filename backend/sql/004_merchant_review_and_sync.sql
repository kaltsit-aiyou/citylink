USE citylink;

-- 一名用户对一家门店最多保留一条评价，数据库唯一约束防止并发重复提交。
CREATE TABLE IF NOT EXISTS merchant_review (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    merchant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    rating TINYINT NOT NULL,
    content VARCHAR(1000) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_merchant_review_author (merchant_id, user_id),
    KEY idx_merchant_review_recent (merchant_id, id),
    CONSTRAINT fk_merchant_review_merchant FOREIGN KEY (merchant_id) REFERENCES merchant(id),
    CONSTRAINT fk_merchant_review_user FOREIGN KEY (user_id) REFERENCES app_user(id),
    CONSTRAINT ck_merchant_review_rating CHECK (rating BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 与门店/评价写入放在同一 MySQL 事务中；Redis 中断后仍能重试失效和 GEO 更新。
CREATE TABLE IF NOT EXISTS merchant_change_event (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    merchant_id BIGINT NOT NULL,
    old_city VARCHAR(50) NULL,
    old_category_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at DATETIME NULL,
    KEY idx_merchant_change_pending (processed_at, id),
    KEY idx_merchant_change_merchant (merchant_id, processed_at),
    CONSTRAINT fk_merchant_change_merchant FOREIGN KEY (merchant_id) REFERENCES merchant(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
