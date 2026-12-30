# CityLink 城邻云｜系统架构设计

版本 V0.6 · 2026-12-29 · 对照阶段 1～2 源码

## 1. 运行结构

当前采用模块化单体，一个 Spring Boot 应用同时提供账户静态页面与 HTTP API。Java 17、Spring Boot 4.1.2、Maven、Spring MVC、Spring Security、JWT、MyBatis Starter 4.1.0、MySQL 和 Spring Data Redis 构成当前技术栈。以下描述源码行为与预期接口，运行证据见路线图。

```mermaid
flowchart TD
    A[账户页面或接口客户端] --> B[Spring Security]
    B --> C[Controller 参数校验]
    C --> D[Service 权限与业务规则]
    D --> E[MyBatis Mapper]
    E --> F[(MySQL)]
    D --> G[MerchantCache 与 MerchantGeoIndex]
    G --> H[(Redis)]
    D --> I[MerchantChangeService]
    I --> E
    I --> G
```

Java 根目录为 `backend/src/main/java/io/github/kaltsitaiyou/citylink/`。

| 位置 | 主要职责 |
| --- | --- |
| `BackendApplication.java` | 启动应用、启用定时调度 |
| `config/`、`security/` | 安全过滤链、JWT 编解码、管理员判断和安全响应 |
| `controller/`、`dto/` | 路由、参数校验、统一响应和异常转换，部分请求与响应使用控制器内部 record |
| `service/` | 账户、审核、经营、公开查询、评价、GEO 和变更补偿 |
| `entity/`、`mapper/` | 数据对象、MyBatis 接口及注解 SQL |
| `cache/` | 分类与详情缓存、重建锁、版本失效 |
| `backend/src/main/resources/` | `application.properties`、`mapper/*.xml` 和 `static/` |

## 2. 配置、身份与响应

- MySQL 默认连接 `localhost:3306/citylink`，应用账号 `citylink_app`，密码取自 `CITYLINK_DB_PASSWORD`。启动时会读取待处理变更数量，须先核实 `merchant_change_event` 等表。
- `CITYLINK_JWT_SECRET` 为 Base64 编码的密钥，解码后至少 32 字节。JWT 使用 HS256，签发者 `citylink`，`sub` 保存用户 ID，签发后 7200 秒到期。受保护请求携带 `Authorization: Bearer <token>`。账户页面退出时删除本地令牌，服务端尚无主动撤销机制。
- Redis 主机与端口取自 `CITYLINK_REDIS_HOST`、`CITYLINK_REDIS_PORT`，默认 `127.0.0.1:6379`，连接及读写超时配置均为 1 秒。启用密码时通过 `SPRING_DATA_REDIS_PASSWORD` 提供。虚拟机地址须从运行后端的 Windows 环境可达。
- 管理员权限通过 `AccountAuthorization` 和 `RoleMapper` 查询当前账户角色。经营资格通过 `merchant_account` 判断，具体门店还要核对 `owner_user_id`。本地账户密码处理边界见 `DATABASE.md`。
- 业务响应结构为 `{"code":200,"message":"查询成功","data":{}}`。登录令牌位于 `data.accessToken`。`ApiExceptionHandler` 处理参数、业务与未预期异常，`SecurityJsonHandler` 负责配置给安全链的认证与拒绝响应。验收需分别核对 HTTP 状态、JSON 格式、无令牌与无效令牌的处理。

## 3. 接口清单

下表是源码中 25 个 HTTP 方法与路径组合。成功码为代码定义。访客可在不发送令牌时访问公开接口。静态首页、`/index.html` 和 `/assets/**` 另行放行。

| 方法与路径 | 身份 | 输入或结果 | 成功码 |
| --- | --- | --- | --- |
| `POST /api/auth/register` | 公开 | username、password，返回用户资料 | 201 |
| `POST /api/auth/login` | 公开 | username、password，返回 accessToken、tokenType、expiresIn | 200 |
| `GET /api/users/me` | 登录 | 本人资料 | 200 |
| `PUT /api/users/me` | 登录 | nickname、avatarUrl | 200 |
| `GET /api/admin/users/count` | 管理员 | 用户总数 | 200 |
| `PUT /api/admin/users/{id}/role` | 管理员 | role 取 USER 或 ADMIN | 200 |
| `GET /api/merchant-categories` | 公开 | 按 sort_order、id 排序 | 200 |
| `GET /api/merchants` | 公开 | 分页，可选 city、categoryId | 200 |
| `GET /api/merchants/search` | 公开 | keyword 必填，支持城市、分类、分页 | 200 |
| `GET /api/merchants/nearby` | 公开 | city、longitude、latitude 必填，可选 radiusKm、categoryId 和分页 | 200 |
| `GET /api/merchants/{id}` | 公开 | 已发布门店详情 | 200 |
| `POST /api/merchant-applications` | 登录 | businessName、licenseNumber、qualificationUrl | 201 |
| `GET /api/merchant-applications/mine` | 登录 | 本人申请记录，按 ID 倒序 | 200 |
| `GET /api/admin/merchant-applications` | 管理员 | 待审列表，按 ID 升序分页 | 200 |
| `PUT /api/admin/merchant-applications/{id}/review` | 管理员 | approved、note，驳回必填说明 | 200 |
| `POST /api/my/merchants` | 经营者 | 创建门店草稿 | 201 |
| `GET /api/my/merchants` | 经营者 | 本人经营的门店列表 | 200 |
| `GET /api/my/merchants/{id}` | 所属经营者 | 查看经营详情 | 200 |
| `PUT /api/my/merchants/{id}` | 所属经营者 | 完整提交门店字段 | 200 |
| `PUT /api/my/merchants/{id}/publish` | 所属经营者 | 发布草稿或重新发布 | 200 |
| `PUT /api/my/merchants/{id}/hide` | 所属经营者 | 下架已发布门店 | 200 |
| `GET /api/merchants/{id}/reviews` | 公开 | 按评价 ID 倒序分页 | 200 |
| `POST /api/merchants/{id}/reviews` | 登录 | rating、content | 201 |
| `PUT /api/merchants/{id}/reviews/mine` | 评价作者 | 修改自己的评分和内容 | 200 |
| `DELETE /api/merchants/{id}/reviews/mine` | 评价作者 | 删除自己的评价 | 200 |

### 参数与错误边界

- 普通列表、搜索、待审申请、评价分页默认 `page=1&size=10`。页码 1～10000，每页 1～50，返回 `items`、`total`、`page`、`size`。名称关键词去除首尾空白后为 1～50 个字符。分类 ID 必须为正数。
- 附近查询默认半径 3 公里，范围大于 0 且不超过 20 公里。城市非空且去除首尾空白后不超过 50 个字符。经度范围为 (-180, 180]，纬度范围为 [-85.05112878, 85.05112878]。默认第 1 页、每页 10 条，页码和页大小均为 1～20，返回 `items`、`hasMore`、`page`、`size`，距离单位为米。
- 入驻字段长度依次为 2～100、5～64、1～512，均不可空白。审核说明最多 500 个字符。`MerchantWriteRequest` 要求分类、名称、城市、地址、简介、经纬度齐全。新建和修改共用该结构，坐标范围同附近查询。
- 评价分值为 1～5 的整数，内容非空白且最长 1000 个字符。参数错误通常为 400，身份无效 401，无权限 403，资源不存在或公开不可见 404，重复或状态冲突 409，未预期异常 500。

## 4. 业务写入和一致性

1. **入驻**。提交时检查已有资格，唯一索引限制待审申请。审核事务只更新仍为 PENDING 的记录，获批时插入经营资格。并发审核或资质冲突需验证受影响行数和事务回滚。
2. **门店**。新建草稿使用 JWT 中的用户 ID。发布允许 DRAFT 或 HIDDEN 转 PUBLISHED，下架仅允许 PUBLISHED 转 HIDDEN。状态更新同时限定所有者和旧状态。编辑、发布及下架会在业务事务中记入变更事件。
3. **评价**。读取、创建与修改先核对门店已发布。删除根据门店和当前用户定位评价，当前实现未额外检查发布状态。增删改在事务内记录变更。公开读取按评价表计算平均分和条数。
4. **提交与恢复**。`MerchantChangeService.record` 写入事件，提交后尝试同步。处理时读取当前门店，推进详情版本、删除上一版缓存、更新 GEO，成功后用新事务标记事件。启动时读取积压状态，调度首延迟和固定延迟均为 5 秒，每批最多 50 条。失败保留事件，下次继续尝试。
5. **边界**。单实例内使用 `AtomicBoolean` 与同步方法协调，不能据此推断多实例互斥或严格实时一致。重试可能多次推进版本，需要验证最终可见数据、积压和故障恢复时间。

## 5. 查询与缓存

| 查询 | 正常路径 | 异常或未命中 |
| --- | --- | --- |
| 分类 | Redis 分类键 | 回源 MySQL，成功后尝试写回 |
| 详情 | 检测到该店有待处理事件时直接查库，否则读版本及对应详情键 | 缓存未命中尝试加锁重建。数据库无公开记录时缓存空值并由服务返回 404 |
| 列表、搜索、评价列表 | MyBatis 查询 MySQL。名称搜索使用 INSTR | 直接排查查询条件、索引和 SQL，不能用详情键判断列表是否命中 |
| 附近 | GEO 按城市和分类取最多 500 个候选，MySQL 复核公开状态和属性，按距离、ID 排序 | 存在待处理标记、索引不可用或候选达到上限且复核丢失记录时，改用 MySQL 的 ST_Distance_Sphere |

GEO 首次查询缺少活动代次时，从有坐标的已发布门店重建。变更时移除旧城市、分类位置，按最新状态决定是否加入。未建立活动代次时可等下一次查询重建。缓存键及表结构见 `DATABASE.md`，并发过程与实验见 `TECH_LEARNING.md`。

## 6. 后续边界

阶段 3～4 增加笔记、互动、关注流和独立圈子流。阶段 5 增加行为采集与推荐流。阶段 6～7 划分活动权益、订单和库存边界。阶段 8 评估模型服务接入。阶段 9 根据实际负载决定拆分和部署方式。Kafka、搜索引擎和微服务组件按需求评估。
