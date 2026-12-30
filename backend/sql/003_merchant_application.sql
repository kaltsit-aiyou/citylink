USE citylink;

-- 每次提交都新增一条申请，驳回后重新申请不会覆盖旧的审核记录。
CREATE TABLE IF NOT EXISTS merchant_application (
                                                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,

    -- 申请人必须是已有的 app_user。
                                                    applicant_user_id BIGINT NOT NULL,

    -- 本阶段由申请人提供经营名称、资质编号和资质材料地址。
                                                    business_name VARCHAR(100) NOT NULL,
                                                    license_number VARCHAR(64) NOT NULL,
                                                    qualification_url VARCHAR(512) NOT NULL,

    -- PENDING：待审；APPROVED：通过；REJECTED：驳回。
                                                    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',

    -- 管理员的审核说明和身份；提交申请时暂时为空。
                                                    review_note VARCHAR(500) NULL,
                                                    reviewer_user_id BIGINT NULL,

                                                    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                                    reviewed_at DATETIME NULL,

    -- 只有待审申请才生成用户 ID；其他状态生成 NULL。
    -- 唯一索引因此阻止同一用户同时提交两条待审申请，
    -- 但允许保留多条已驳回的历史申请。
                                                    pending_applicant_user_id BIGINT
                                                        GENERATED ALWAYS AS (
                                                            CASE WHEN status = 'PENDING'
                                                                     THEN applicant_user_id
                                                                 ELSE NULL
                                                                END
                                                            ) STORED,

                                                    UNIQUE KEY uk_merchant_application_pending
                                                        (pending_applicant_user_id),

                                                    KEY idx_merchant_application_applicant
                                                        (applicant_user_id, id),

                                                    KEY idx_merchant_application_status
                                                        (status, id),

                                                    CONSTRAINT fk_merchant_application_applicant
                                                        FOREIGN KEY (applicant_user_id) REFERENCES app_user(id),

                                                    CONSTRAINT fk_merchant_application_reviewer
                                                        FOREIGN KEY (reviewer_user_id) REFERENCES app_user(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 审核通过后的商户身份。
-- user_id 为主键：一个用户在本版只有一个商户身份；
-- 后续同一商户身份可以管理多家门店。
CREATE TABLE IF NOT EXISTS merchant_account (
                                                user_id BIGINT NOT NULL PRIMARY KEY,
                                                business_name VARCHAR(100) NOT NULL,
                                                license_number VARCHAR(64) NOT NULL,

    -- 记录是根据哪一条获批申请建立的。
                                                application_id BIGINT NOT NULL,
                                                created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 防止同一个资质编号被用于两个已获批的商户身份。
                                                UNIQUE KEY uk_merchant_account_license (license_number),
                                                UNIQUE KEY uk_merchant_account_application (application_id),

                                                CONSTRAINT fk_merchant_account_user
                                                    FOREIGN KEY (user_id) REFERENCES app_user(id),

                                                CONSTRAINT fk_merchant_account_application
                                                    FOREIGN KEY (application_id) REFERENCES merchant_application(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;