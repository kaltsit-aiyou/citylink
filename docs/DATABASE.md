# CityLink 城邻云｜数据库设计

版本 V0.4 · 2026-12-29 · 当前结构依据为 `backend/sql/` 和 MyBatis 映射

## 1. 脚本与运行依赖

| 脚本 | 定义 | 注意事项 |
| --- | --- | --- |
| `001_account.sql` | app_user | 创建 citylink 库及账户表，已有库表需要另核结构 |
| `002_merchant_discovery.sql` | merchant_category、merchant | 包含示例分类 1～3 和杭州示例门店 1001～1003 |
| `003_merchant_application.sql` | merchant_application、merchant_account | 依赖账户表和申请记录 |
| `004_merchant_review_and_sync.sql` | merchant_review、merchant_change_event | 依赖门店和账户。公开查询引用评价表，应用初始化会读取待处理事件 |

新环境按 001～004 的依赖顺序准备。脚本共定义七张表，未据此推断本机已完成迁移。`CREATE TABLE IF NOT EXISTS` 不补已有表的缺列、索引和外键。002 遇到重复键不会按脚本内容刷新旧示例记录。既有环境先比对结构和数据，再决定增量迁移方案。不要用删除重建作为默认迁移步骤。

### 关系概览

```mermaid
erDiagram
    app_user ||--o{ merchant_application : "申请人"
    app_user o|--o{ merchant_application : "审核人"
    app_user ||--o| merchant_account : "取得资格"
    merchant_application ||--o| merchant_account : "批准后建立"
    merchant_category ||--o{ merchant : "分类"
    app_user o|--o{ merchant : "经营者"
    app_user ||--o{ merchant_review : "评价作者"
    merchant ||--o{ merchant_review : "收到评价"
    merchant ||--o{ merchant_change_event : "产生变更"
```

除 `merchant_account` 外，每表以自增 BIGINT 类型的 `id` 为主键。下文未注明可空的业务字段均为非空。`created_at` 默认为当前时间，具有 `updated_at` 的表在更新时由数据库维护该字段，时间字段类型为 DATETIME。

## 2. 账户 app_user

| 字段 | 类型及约束 | 作用 |
| --- | --- | --- |
| `id` | `BIGINT`，主键、自增 | 用户 ID |
| `username` | `VARCHAR(50)`，非空、唯一 | 登录用户名 |
| `password` | `VARCHAR(255)`，非空 | 当前本地验收代码直接保存的测试密码 |
| `nickname` | `VARCHAR(50)`，非空 | 显示昵称，注册时默认为用户名 |
| `avatar_url` | `VARCHAR(512)`，可为空 | 头像地址 |
| `role` | `VARCHAR(16)`，非空，默认 `USER` | 平台账户角色 |
| `created_at` | `DATETIME`，非空 | 创建时间 |
| `updated_at` | `DATETIME`，非空 | 更新时间 |

`uk_app_user_username` 保证用户名唯一。先查重可以返回较清楚的业务提示，唯一索引仍是并发注册时防止重复数据的最终约束。

账户层只定义 `USER` 和 `ADMIN` 两个账户角色。管理员权限按 JWT 的用户 ID 查询数据库当前 `role`。不能只依据客户端传来的角色值授予权限。当前没有单独的角色表、权限表或完整 RBAC 模型。

后端通过 `citylink_app` 账号连接 MySQL，密码从 `CITYLINK_DB_PASSWORD` 读取。

当前 `password` 为明文测试值，只能用于受控本地环境。具有数据库读取权限的人可以看到它。数据库备份或导出也可能暴露它。不得使用真实账号密码或公开部署。进入真实用户场景前需恢复单向密码摘要，并决定测试账号的重置或迁移方式。历史版本的 `password_hash` 无法反推出原密码。

## 3. 分类与门店

| 表 | 字段与约束 |
| --- | --- |
| `merchant_category` | id。name VARCHAR(50) 唯一。sort_order INT 默认 0。分类接口按 sort_order、id 升序 |
| `merchant` 关联 | id。category_id BIGINT 外键指向分类。owner_user_id BIGINT 可空，外键指向 app_user。示例门店允许无经营者 |
| `merchant` 展示 | name VARCHAR(100)、city VARCHAR(50)、address VARCHAR(255)、description VARCHAR(1000) |
| `merchant` 位置 | longitude、latitude 均为 DECIMAL(9,6)，库表允许空值。经营端写入请求要求两者必填 |
| `merchant` 状态 | status VARCHAR(16) 默认 PUBLISHED，created_at、updated_at。经营端创建时显式写 DRAFT，发布后 PUBLISHED，下架为 HIDDEN |

- `idx_merchant_public(status, city, category_id, id)` 支持按公开状态和位置过滤。缺少城市条件时需结合执行计划分析可用索引列和排序成本。
- `idx_merchant_owner(owner_user_id)` 面向归属查询。经营资格由服务层核对，门店外键只证明账户存在。
- `idx_merchant_name(name)` 已定义。名称搜索使用 `INSTR(m.name, #{keyword}) > 0`，不能据此承诺普通 B 树索引能高效完成任意子串搜索。

## 4. 入驻申请与经营资格

| 表 | 字段与约束 |
| --- | --- |
| `merchant_application` | id、applicant_user_id BIGINT、business_name VARCHAR(100)、license_number VARCHAR(64)、qualification_url VARCHAR(512)、status VARCHAR(16) 默认 PENDING、created_at |
| 审核信息 | review_note VARCHAR(500)、reviewer_user_id BIGINT、reviewed_at DATETIME，均可空。申请人和审核人都关联 app_user |
| 生成列 | pending_applicant_user_id BIGINT STORED。待审时等于申请人 ID，其余状态为 NULL。唯一索引 uk_merchant_application_pending 限制并发待审申请 |
| `merchant_account` | user_id BIGINT 主键兼账户外键、business_name VARCHAR(100)、license_number VARCHAR(64) 唯一、application_id BIGINT 唯一且关联申请、created_at |

申请历史按 `(applicant_user_id, id)` 检索，审核队列按 `(status, id)` 检索。审核以旧状态 PENDING 为条件更新为 APPROVED 或 REJECTED。获批后在同一事务建立资格。被驳回的记录保留，重提生成新行。不同用户对同一资质的申请可能同时存在，获批资格受唯一约束限制。经营者身份不要求把账户角色改为 ADMIN。

## 5. 评价与变更事件

| 表 | 字段 | 约束与用途 |
| --- | --- | --- |
| `merchant_review` | id、merchant_id BIGINT、user_id BIGINT、rating TINYINT、content VARCHAR(1000)、created_at、updated_at | 门店和作者均有外键。CHECK 限制 1～5 分，唯一键 (merchant_id, user_id) 限制每人每店一条，索引 (merchant_id, id) 支持倒序分页 |
| `merchant_change_event` | id、merchant_id BIGINT、old_city VARCHAR(50) 可空、old_category_id BIGINT 可空、created_at、processed_at 可空 | merchant_id 外键关联门店。索引 (processed_at, id) 用于扫描积压，(merchant_id, processed_at) 用于按门店核对 |

平均分按 `COALESCE(ROUND(AVG(rating), 1), 0)` 计算，评价数取 `COUNT(*)`。两项都是查询结果，门店表没有冗余评分列。

编辑、上下架、评价增删改时，业务写入与变更事件共同提交。旧城市和分类用于清理旧 GEO 成员。评价变更可不带旧位置。`processed_at IS NULL` 表示尚未标记处理完成。重试读取门店的当前状态，成功后独立事务填写处理时间。

## 6. Redis 键与生命周期

下表统一省略前缀 `citylink:merchant:`。花括号表示变量，实际键不含花括号。

| 键的剩余部分 | 内容与生命周期 |
| --- | --- |
| `categories:v1` | 分类 JSON，3600～3719 秒 |
| `version:v1:{id}` | 详情版本，缺失按 0 读取。变更时递增并设置 1 天有效期 |
| `detail:v1:{id}:{version}` | 公开详情 JSON，600～719 秒。查无公开门店时存空字符串 90～119 秒 |
| `rebuild-lock:v1:{完整缓存键}` | 持锁者 UUID，15 秒，释放时比较令牌 |
| `geo:active:v1` | 当前可用的索引代次 |
| `geo:keys:v1:{代次}` | 该代次登记的 GEO 键集合 |
| `geo:v1:{代次}:{城市}:{all或分类ID}` | 以门店 ID 为成员的地理位置索引。新建代次时临时键有效期 1 小时，发布前取消临时过期 |

## 7. 只读核对

以下 SQL 为验收用查询，未在本次修订时执行。在已选中 citylink 库的环境中核对连接目标、列、索引、约束、数据和待处理事件。

```sql
SELECT DATABASE(), CURRENT_USER();
SHOW TABLES;
SHOW CREATE TABLE app_user;
SHOW CREATE TABLE merchant_category;
SHOW CREATE TABLE merchant;
SHOW CREATE TABLE merchant_application;
SHOW CREATE TABLE merchant_account;
SHOW CREATE TABLE merchant_review;
SHOW CREATE TABLE merchant_change_event;

SELECT status, COUNT(*) AS stores FROM merchant GROUP BY status;
SELECT merchant_id, COUNT(*) AS reviews, ROUND(AVG(rating), 1) AS avg_rating
FROM merchant_review GROUP BY merchant_id;
SELECT COUNT(*) AS pending, MIN(created_at) AS oldest
FROM merchant_change_event WHERE processed_at IS NULL;
```

核对应用账号能否完成业务读写。建表权限与业务权限分开检查。若结构不一致，记录差异、迁移方式和复验结果，保留已有用户及业务数据。

## 8. 后续设计草图

以下名称仅用于讨论，未计入现有七张表。

- `note`：作者、标题、正文、可选关联门店、状态及时间。
- `note_image`：笔记与图片地址、显示顺序的关系。
- `note_comment`：所属笔记、作者、内容和时间。
- `note_like`、`note_favorite`：用户与笔记的点赞、收藏关系。同一用户对同一笔记不能重复建立同类关系。

图片存储位置、删除策略和具体索引在阶段 3 笔记功能设计时确定。

- `user_follow`：关注者、被关注者和关注时间。同一对用户不能重复关注，也不能关注自己。
- `interest_circle`：圈子基本信息及创建者。
- `circle_member`：圈子、用户、圈内身份及加入时间。同一用户在同一圈子仅保留一条成员关系。
- `circle_post`、`circle_post_comment`：圈内讨论和评论。发布权限须在业务层检查成员关系及圈内身份。

关注 Feed 和圈子 Feed 的查询或投递方案，在相应业务落地时结合实际数据量确定。

阶段 5～8 根据实际需求补充行为曝光、兴趣权重、推荐结果、圈子活动、库存、权益、订单和模型版本等设计。阶段 9 评估服务边界及数据归属。确定字段、约束和迁移脚本后再列入实表清单。
