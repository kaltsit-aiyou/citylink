-- 选择项目数据库。此脚本只操作 citylink 库。
USE citylink;

-- 分类表：一条记录代表一种门店分类，例如“咖啡茶饮”。
CREATE TABLE IF NOT EXISTS merchant_category (
    -- 分类 ID 是主键，用于让门店引用一个稳定的分类编号。
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,

    -- 分类名称不能为空，也不能与另一条分类重复。
    name VARCHAR(50) NOT NULL,

    -- 数值越小，分类列表中的位置越靠前。
    sort_order INT NOT NULL DEFAULT 0,

    -- 数据库负责保证分类名称唯一。
    UNIQUE KEY uk_merchant_category_name (name)
    );

-- 门店表：保存公开展示所需的信息，同时预留经营者和位置字段。
CREATE TABLE IF NOT EXISTS merchant (
    -- 每家门店的唯一 ID。
                                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,

    -- 所属分类；通过下方外键关联 merchant_category。
                                        category_id BIGINT NOT NULL,

    -- 经营者的用户 ID。预置示例门店暂时没有经营者，所以允许 NULL。
                                        owner_user_id BIGINT NULL,

                                        name VARCHAR(100) NOT NULL,
    city VARCHAR(50) NOT NULL,
    address VARCHAR(255) NOT NULL,
    description VARCHAR(1000) NOT NULL,

    -- 后续“附近门店”会用到经纬度；当前普通列表不依赖它们。
    longitude DECIMAL(9, 6) NULL,
    latitude DECIMAL(9, 6) NULL,

    -- 目前公开接口只读取 PUBLISHED 门店。
    -- 后续商户维护会增加待发布、下架等状态流转。
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',

    -- 创建时间在插入时生成；修改时间在更新该行时变化。
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
    ON UPDATE CURRENT_TIMESTAMP,

    -- 对公开列表常用的状态、城市、分类和 ID 建立组合索引。
    KEY idx_merchant_public (status, city, category_id, id),

    -- 为后续“查询我经营的门店”预留索引。
    KEY idx_merchant_owner (owner_user_id),

    -- 后续按名称搜索时可评估使用该索引。
    KEY idx_merchant_name (name),

    -- 阻止门店指向不存在的分类。
    CONSTRAINT fk_merchant_category
    FOREIGN KEY (category_id) REFERENCES merchant_category(id),

    -- 有经营者时，该用户必须存在于 app_user。
    CONSTRAINT fk_merchant_owner
    FOREIGN KEY (owner_user_id) REFERENCES app_user(id)
    );

-- 使用固定 ID，方便接口实验时知道要请求哪条记录。
-- 再次执行脚本时，遇到相同主键不覆盖已有分类。
INSERT INTO merchant_category (id, name, sort_order) VALUES
                                                         (1, '咖啡茶饮', 10),
                                                         (2, '餐饮美食', 20),
                                                         (3, '休闲娱乐', 30)
    ON DUPLICATE KEY UPDATE id = id;

-- 这些都是演示数据，不代表真实存在的商户。
-- 三家店位于同一城市，便于练习分类及城市筛选。
INSERT INTO merchant
(id, category_id, name, city, address, description,
 longitude, latitude, status)
VALUES
    (1001, 1, '湖畔咖啡（示例）', '杭州', '杭州市示例路 1 号',
     '提供咖啡和简餐的演示门店。', 120.149500, 30.250200, 'PUBLISHED'),
    (1002, 2, '街角面馆（示例）', '杭州', '杭州市示例路 2 号',
     '提供面食的演示门店。', 120.152000, 30.252000, 'PUBLISHED'),
    (1003, 1, '巷口茶舍（示例）', '杭州', '杭州市示例路 3 号',
     '提供茶饮的演示门店。', 120.154000, 30.253000, 'PUBLISHED')
    ON DUPLICATE KEY UPDATE id = id;