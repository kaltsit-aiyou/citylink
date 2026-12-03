# CityLink 技术学习与八股复盘

- 文档版本：V0.2
- 对应项目蓝图：阶段 1——工程搭建与用户系统
- 首次记录日期：2026-11-25
- 本次核对日期：2026-12-03
- 范围：账户基础切片已经使用的技术，以及当前工作区正在开发的统一响应、异常处理和基础管理员权限
- 状态说明：账户基础切片有此前的验收记录；本次新增的统一响应和权限代码尚未提交、尚未完成数据库及接口验收。下文会明确区分两者。
- 更新原则：开发过程中记录疑问；完成切片或阶段验收时核对实际代码、测试和运行结果，再更新完成状态。计划使用但尚未引入的技术，不写成“已经掌握或实现”。

## 1. 先记住一条完整调用链

以“登录后查看个人资料”为例：

**浏览器页面 → JavaScript `fetch` 请求 → HTTP → Spring Security 检查 JWT → Spring MVC 的 `UserController` → `UserService` → MyBatis 的 `UserMapper` → JDBC 数据库连接 → MySQL `app_user` 表 → JSON 响应 → JavaScript 更新页面。**

学习八股时，先问“这个概念位于调用链的哪一段”，再回答“它解决了什么问题”。这样能把理论和自己写过的代码连起来。

### 启动项目和处理请求是两件事

启动项目时，`BackendApplication` 启动 Spring Boot。应用读取 `application.properties`，创建和配置 Controller、Service、Mapper、安全过滤链等组件，然后开始监听端口。**这些类不是按 IDEA 左侧目录从上到下依次执行的。**

用户打开网站后，Spring Boot 提供 `static` 中的页面和 JavaScript。用户点击注册、登录或保存资料时，JavaScript 才会向后端发送 HTTP 请求。`/api` 是请求网址的一部分，不要求项目里存在同名 Java 文件夹。当前工作区确实增加了 `api` 包，但它的包名与 URL 中的 `/api` 仍是两回事：URL 由 Controller 上的映射注解决定。

`SecurityConfig` 主要在启动时定义安全规则；**每次请求经过的是由这些规则建立的安全过滤链**。`UserAccount` 是承载用户数据的对象，不是调用链中主动执行的一层。`001_account.sql` 用来建表，也不会在每次访问网站时重新执行。

当前 `pom.xml` 使用 **Java 17、Spring Boot 4.1.2、MyBatis Spring Boot Starter 4.1.0**。早期项目蓝图写过 Spring Boot 3.x；学习**当前代码**时，以实际 `pom.xml` 为准。

## 2. 当前技术清单与职责

| 技术 | 在当前项目中做什么 | 到哪里看 |
| --- | --- | --- |
| Java 17 | 编写启动类、接口、业务类、数据类和测试；使用 `record`、注解、lambda | `BackendApplication`、`UserService`、测试类 |
| Maven | 读取 `pom.xml`，管理依赖，编译并运行测试 | `pom.xml`、Maven 工具窗口 |
| Spring Boot | 创建 Spring 容器，自动配置 Web、数据源等组件，启动应用 | `BackendApplication` |
| Spring MVC | 将 URL 和 HTTP 方法映射到 Controller，处理 JSON 请求与响应 | `AuthController`、`UserController` |
| Bean Validation | 在业务执行前检查用户名、密码、昵称等输入 | `@Valid`、`@NotBlank`、`@Size`、`@Pattern` |
| Spring Security | 决定匿名请求和登录后请求能访问哪些资源 | `SecurityConfig` |
| 本地明文测试密码、JWT | 本地数据库保存测试密码；登录后签发和验证身份令牌 | `UserService`、安全配置 |
| MyBatis、JDBC | 将 Java 方法与 SQL 连接起来，并访问数据库 | `UserMapper` |
| MySQL 8 | 持久保存账号和个人资料，用唯一约束防止重名 | `app_user` 表 |
| HTML、CSS、JavaScript | 展示注册、登录、资料页面，并调用 `/api` 接口 | `static` 目录中的页面与资源 |
| JUnit 5、Spring Boot Test | 检查应用能启动、Mapper 能查询数据库 | `BackendApplicationTests` |
| Git、GitHub | 记录阶段成果，并把本地提交同步到远程仓库 | `git status`、`git commit`、`git push` |

当前工作区还增加了**尚未验收**的代码：

| 能力 | 解决的问题 | 对应代码 |
| --- | --- | --- |
| 统一响应 | 让业务接口按 `code`、`message`、`data` 返回结果 | `ApiResponse`、相关 Controller |
| 全局异常处理 | 集中转换参数错误、业务错误和未预期异常 | `ApiExceptionHandler` |
| 安全错误响应 | 让安全过滤链产生的 401、403 返回 JSON | `SecurityJsonHandler` |
| 基础管理员权限 | 根据数据库中的当前角色限制管理员接口 | `AccountAuthorization`、`AdminUserController`、`AdminUserService`、`RoleMapper` |

本阶段**没有实际引入** Redis、Kafka、Elasticsearch、微服务、Vue 或 Nginx。它们出现在长期蓝图中，不应在介绍当前项目经历时说成已实现。

## 3. 从浏览器到 Controller：HTTP 与计算机网络

浏览器访问 `http://localhost:8080` 时，`localhost` 指这台电脑，`8080` 是后端监听的端口。如果后端没有启动，浏览器可能显示“连接被拒绝”；这意味着尚未建立到应用的连接，不等于 Controller 返回了 404。

账户基础接口对应关系：

| 操作 | HTTP 请求 | 成功结果 |
| --- | --- | --- |
| 注册 | `POST /api/auth/register` | `201 Created` |
| 登录 | `POST /api/auth/login` | `200 OK`，返回令牌 |
| 查看资料 | `GET /api/users/me` | `200 OK`，返回资料 |
| 修改资料 | `PUT /api/users/me` | `200 OK`，返回更新后的资料 |

例如，用户点击“保存修改”后，页面中的 JavaScript 会发送 `PUT /api/users/me`，请求体中放入昵称和头像地址。`/api/users/me` 是 **HTTP 路径**，不是要求 Java 项目存在 `api/users/me` 文件夹。Spring MVC 根据 Controller 上的路径注解找到处理方法。

当前工作区另有两个待验收的管理员接口：`GET /api/admin/users/count` 查询用户数，`PUT /api/admin/users/{id}/role` 修改指定用户的角色。存在 Controller 方法只说明代码已经写出；还要经过数据库结构、身份和权限测试，才能记录为功能验收通过。

**面试联系：**

- HTTP 请求由方法、路径、请求头和可选的请求体组成。注册、登录的 JSON 放在请求体中；登录后的身份令牌放在 `Authorization: Bearer ...` 请求头中。
- `400` 通常表示请求参数不合要求；本项目用 `401` 表示没有有效身份；`403` 表示有身份但无权执行；`404` 表示资源未找到；注册用户名冲突在业务代码中约定返回 `409`。
- TCP 负责建立连接并可靠传输；HTTP 规定应用层如何请求与响应。本地的 `http://` 适合开发演示，未来公开部署涉及密码和令牌时应使用 HTTPS。
- 页面与 API 都由同一个 Spring Boot 应用提供，使用相同的协议、主机和端口，因此当前页面调用 `/api` 不需要额外的跨域配置。

阅读顺序：[小林 Coding：HTTP 常见面试题](https://xiaolincoding.com/network/2_http/http_interview.html) → [计算机网络面试题](https://xiaolincoding.com/interview/network.html)。读的时候用浏览器开发者工具的“网络”面板，对照自己发出的请求、状态码和响应。

## 4. Spring、Spring Boot 与 Java：对象从哪里来

`BackendApplication` 上的 `@SpringBootApplication` 标记应用入口。启动时，Spring 从入口类所在的包及其子包查找相关组件。`AuthController`、`UserController` 是接口层，`UserService` 是业务层，`UserMapper` 是数据库访问层。

**IoC（控制反转）**：对象的创建与管理主要交给 Spring 容器。**DI（依赖注入）**：例如 `AuthController` 的构造方法需要 `UserService`，Spring 找到对应 Bean 后把它传入。`@Service` 让 `UserService` 成为可管理的组件；如果缺少这个 Bean，Controller 就无法完成构造注入。

**自动配置**：引入对应依赖、提供必要配置后，Spring Boot 能按条件创建基础组件。例如项目配置了数据源地址和账号，相关依赖会参与建立数据库访问能力。自动配置并不意味着任何类都无需声明；自己的业务类仍要放在扫描范围内并使用适当注解。

### 注解、注释和常见语法

`@RestController`、`@Service`、`@Mapper` 等以 `@` 开头的写法是 **Java 注解**。框架读取注解，识别类或方法应该承担什么职责。注解不是注释：`//` 和 `/* ... */` 才是给人阅读、不会作为业务指令执行的注释。

| 写法 | 在当前项目中的意义 |
| --- | --- |
| `private` | 属性只能在所属类内直接访问，外部通过允许的方法使用 |
| `final UserService userService` | 构造完成后，该字段不能再指向另一个对象 |
| `record RegisterRequest(...)` | 简洁地定义一组请求数据，使用 `request.username()` 读取其中的值 |
| `interface UserMapper` | 声明可调用的数据库操作方法 |
| `Long.parseLong(jwt.getSubject())` | 将 JWT 中表示用户 ID 的字符串转成 `long` |
| `条件 ? 值一 : 值二` | 三元表达式：根据条件选择一个值 |
| `() -> userMapper.countUsers()` | lambda：把一段稍后执行的操作传给测试方法 |

`assertDoesNotThrow` 是 JUnit 提供的方法，不是 Java 关键字。它检查传入的操作执行时是否抛出异常；如果抛出异常，测试失败。

### `UserAccount` 为什么有 getter 和 setter

`UserAccount` 表示后端内存中的一条账户数据，包含 `id`、`username`、`password`、`nickname`、`avatarUrl`。MyBatis 查询数据库后，需要将结果映射为 Java 对象；这个类提供的 `set...()` 方法可用于填入属性。业务代码通过 `get...()` 读取属性。

网站用户**不能直接调用**这个 Java 类。例如用户修改昵称，是浏览器发出请求，后端验证身份并调用 Mapper 执行更新 SQL。单独调用 `setNickname()` 只改变内存中的对象，**不会自动把修改保存到数据库**。

结合 [小林 Coding：Spring 面试题](https://xiaolincoding.com/interview/spring.html) 复习 IoC、Bean、构造注入、自动配置和 Spring MVC；Java 语法可结合其 [Java 基础面试题](https://xiaolincoding.com/interview/java.html)。项目中的构造注入也可对照 [Spring 官方说明](https://docs.spring.io/spring-framework/reference/7.0/core/beans/dependencies/factory-collaborators.html)。

## 5. Spring MVC：请求为什么能变成 Java 对象

`@RequestMapping("/api/auth")` 给 `AuthController` 设置共同路径，`@PostMapping("/login")` 指定具体的 POST 路径；两者合起来就是 `POST /api/auth/login`。`@RequestBody` 把请求体中的 JSON 读成 Java 请求对象；`@Valid` 触发字段上的校验注解。校验不通过时，请求不应继续执行正常注册逻辑。

### `AuthController`：注册和登录

注册请求进入 `register()` 后，`RegisterRequest` 接收用户名、密码。`@NotBlank` 要求不是空白内容，`@Size` 限制长度，`@Pattern` 限制用户名使用英文字母、数字和下划线。Controller 调用 `UserService.register()`；成功时使用 `ResponseEntity` 设置 **201 Created**。

登录请求进入 `login()` 后，`LoginRequest` 接收用户名、密码。Controller 调用 `UserService.login()` 获得令牌，再构造包含 `accessToken`、`tokenType` 和 `expiresIn` 的 `LoginResponse`。这里返回的 `7200` 秒是告诉客户端的有效时长；`UserService` 生成令牌时也设置了对应的到期时间。

当前工作区把上述成功结果放进 `ApiResponse` 的 `data` 字段。例如登录返回的是外层 `{code, message, data}`，其中 `data` 才是 `LoginResponse`。HTTP 状态码和 JSON 里的 `code` 是两个位置：前者在响应状态行中，后者在响应体中；当前实现希望它们在正常情况下保持一致。

### `UserController`：查看和修改自己的资料

`@RequestMapping("/api/users")` 与 `@GetMapping("/me")` 合起来是 `GET /api/users/me`。`@AuthenticationPrincipal Jwt jwt` 让 Spring 把已通过安全检查的 JWT 提供给方法。项目把用户 ID 放在 JWT 的 `subject` 中，因此 `jwt.getSubject()` 得到用户 ID 字符串，再由 `Long.parseLong(...)` 转为数字，交给 `UserService.getProfile(id)`。

`@PutMapping("/me")` 对应 `PUT /api/users/me`。它同样从 JWT 取得当前用户 ID，用 `@RequestBody` 读取要修改的资料，并由 `@Valid` 检查：

- `nickname` 使用 `@NotBlank` 和 `@Size(max = 50)`：不能是空白，最多 50 个字符。
- `avatarUrl` 使用 `@Size(max = 512)`：最多 512 个字符；未标记 `@NotBlank`，可以不填。

**要修改哪个用户，由已验证 JWT 中的用户 ID 决定，不由浏览器在请求体里随意指定。**

Controller 应负责接收请求、选择返回状态和调用业务层；注册规则、密码核对、资料修改等放在 `UserService`。注册和资料接口返回的 `UserProfile` 只包含 ID、用户名、昵称和头像地址，不包含 `password`。这里要记住：**数据库对象有什么字段，不代表接口就应该把这些字段全部返回给浏览器。**

## 6. 登录与授权：密码、JWT、安全规则

### 本地验收版：保存和核对密码

当前工作区中，注册时 `UserService` 把测试密码原文写入 `app_user.password`；登录时按用户名查询并比较密码。`UserProfile` 和 HTTP 响应不返回密码。后端注册接口限制密码为 8～64 个字符，已经没有 BCrypt 的 72 字节校验；但前端 `app.js` **仍保留**最多 72 个 UTF-8 字节的限制。因此不能说整个注册流程已经移除这个限制。

旧版账号如果只有 `password_hash`，其中的单向摘要无法还原为原密码。当前 SQL 使用 `CREATE TABLE IF NOT EXISTS`，不会自动把旧表升级为新结构。若决定在本地删除旧表并重建，旧账号、角色和个人资料会被清空，必须重新注册测试账号；这一步不能仅凭代码变更推断已经执行。

明文密码会被数据库读权限、数据库备份和误传的导出文件直接暴露。只使用受控的本地测试账号，不要用真实账号密码或公开部署；进入真实用户场景前恢复单向密码摘要，并安排已有测试账号的重置或迁移。

### JWT：让后续请求证明登录身份

登录成功后，`UserService` 生成 JWT。JWT 通常由**头部、载荷、签名**三段组成：

```text
头部.载荷.签名
```

当前令牌包含签发者、用户 ID、签发时间和到期时间。用户 ID 放在 `subject`；签名算法为 HS256；实际到期时间由生成令牌时设置为签发后的 **7200 秒**。

客户端访问 `/api/users/me` 时携带 `Authorization: Bearer <令牌>`。安全过滤链验证签名和有效期；验证成功后，Controller 才从令牌的 `subject` 取得用户 ID。**签名用于检查令牌是否被篡改，不等于加密**；JWT 载荷不应存放密码等秘密。

这也解释了为什么一个网站使用一段时间后可能要求重新登录：身份凭证过期了。不过，“固定时间到期”和“长时间无操作才到期”是两种不同规则；当前 JWT 使用的是从签发时间算起的固定有效期。

当前安全规则允许匿名读取首页与静态资源、访问注册和登录接口；个人资料接口需要有效令牌。页面把令牌放在当前标签页的 `sessionStorage`，刷新页面仍可读取；退出登录会删除本地令牌。当前没有服务端令牌撤销功能，因此“点击退出”并不等于已复制出去的令牌立即失效。

当前本地版本的明文测试密码用于登录时核对；JWT 用于后续请求的身份认证。密码读写发生在 `UserService`、`UserMapper` 和 MySQL，令牌签发与验证涉及 `UserService` 和安全配置。两者承担不同职责。

结合 [Spring Security 官方 JWT 文档](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) 理解 Bearer 请求头、签名验证和身份信息。以后如改用 Cookie 登录，应重新审视当前的 CSRF 配置。

## 7. MyBatis、MySQL：数据为什么可靠

`UserMapper` 上的 `@Mapper` 让 MyBatis 识别接口。`@Select`、`@Insert`、`@Update` 指定 SQL；`@Param` 将方法参数命名。`#{username}` 会把值作为预编译 SQL 的参数绑定，不能把用户输入直接拼到 SQL 文本里。查询中的 `AS avatarUrl` 用于把数据库列名对应到 Java 属性名。[MyBatis 官方参数说明](https://mybatis.org/mybatis-3/sqlmap-xml.html)

### 为什么没有 `implements UserMapper`

`UserMapper` 是接口，但项目中不需要手写一个 `class ... implements UserMapper`。MyBatis 在运行时创建实现该接口的**代理对象**，Spring 再把它注入 `UserService`。因此业务代码可以直接调用 `userMapper.findById(id)` 等方法；代理对象负责找到对应 SQL、访问数据库，并将结果映射为 `UserAccount`。

```text
UserService 调用 UserMapper 接口方法
→ MyBatis 代理对象执行对应 SQL
→ MySQL 返回结果
→ MyBatis 映射成 UserAccount
→ UserService 继续处理
```

工作区脚本中 `app_user` 表的关键设计：

- `id`：自增主键，用于稳定标识用户。
- `username`：非空，且具有唯一索引 `uk_app_user_username`。
- `password`：本地验收用的明文测试密码；新建表中不能为空。
- `nickname`、`avatar_url`：个人资料；头像地址可以为空。
- `role`：工作区新增的基础角色字段，默认 `USER`；实际旧表是否已有该列需要查询数据库。
- `created_at`、`updated_at`：记录创建和修改时间。

注册前用 `countByUsername` 查询，可以尽早给出提示；**最终防重仍依赖数据库唯一约束**。因为两个人同时注册相同用户名时，二者都可能先查到“尚未存在”，只有数据库约束能在写入时阻止重复。代码捕获重复键异常并转换为业务响应。

`UserService` 的几个方法可以这样记：

| 方法 | 主要流程 |
| --- | --- |
| `register()` | Controller 校验输入 → 查询用户名 → 写入明文测试密码 → 返回不含密码的资料 |
| `login()` | 查询用户 → 核对密码 → 设置 JWT 内容和到期时间 → 签名并返回令牌 |
| `getProfile()` | 按 ID 查用户 → 转成 `UserProfile` 返回 |
| `updateProfile()` | 整理头像地址 → 执行更新 SQL → 重新查询最新资料 |

学习索引时，先从本项目的“按用户名查找”和“用户名必须唯一”出发，再阅读 [小林 Coding：索引常见面试题](https://xiaolincoding.com/mysql/index/index_interview.html)。事务的 ACID、隔离级别和 MVCC 是下一步理解并发写入的基础，可阅读 [事务隔离级别是怎么实现的](https://xiaolincoding.com/mysql/transaction/mvcc.html)。当前账户代码**没有自行实现一套复杂的多步骤事务流程**，不要把读过的事务原理说成项目里已经全部用过。

## 8. Maven、运行配置、测试与 Git：如何得到可复现的成果

### Maven 和 `pom.xml`

**Maven 是管理和构建 Java 项目的工具；`pom.xml` 是 Maven 读取的项目配置文件。** IDEA 用于编写和调试代码，Maven 则按 `pom.xml` 准备依赖、编译、测试和打包。不要把 IDEA、Maven、Spring Boot 当成同一个东西。

`pom.xml` 定义项目坐标、父 POM、Java 版本、依赖和插件。Spring Boot 父 POM 管理许多依赖版本，因此部分依赖不用逐项写版本。Maven 从仓库获取依赖，缓存在本机的 `.m2/repository`；依赖需要的其他库也可能被一并引入。

`mysql-connector-j` 标为 `runtime`，表示它主要在运行和测试时需要；测试依赖标为 `test`，不会作为正常运行依赖使用。项目的 Maven Wrapper 配置了 Maven **3.9.16**；`wrapperVersion=3.3.4` 是 Wrapper 脚本版本，两者不是一回事。

在 `backend` 目录运行 `.\mvnw.cmd test`，意思是使用项目提供的 Windows Maven 包装器执行测试阶段。Maven 会先处理测试所需的资源和编译，再执行测试。`BUILD SUCCESS` 表示**这次构建及运行的测试通过**，不能据此断言所有业务功能都正确。IDEA 的“Maven 重新加载项目”是让 IDE 重新读取依赖模型；它与实际运行 `test` 是两件事。

学习资料：[Maven POM](https://maven.apache.org/guides/introduction/introduction-to-the-pom.html)、[依赖范围](https://maven.apache.org/guides/introduction/introduction-to-dependency-mechanism.html)、[构建生命周期](https://maven.apache.org/guides/introduction/introduction-to-the-lifecycle.html)。

### `application.properties`：程序运行时读什么配置

`application.properties` 通常放在 `src/main/resources`，由 Spring Boot 在程序启动时读取。配置一般写成“配置名＝配置值”；以 `#` 开头的行是说明用途的注释。例如：

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/citylink
spring.datasource.username=citylink_app
spring.datasource.password=${CITYLINK_DB_PASSWORD}
```

数据库 URL 指向要连接的数据库；用户名指定使用哪个数据库账号；`${CITYLINK_DB_PASSWORD}` 表示从同名环境变量取密码，不应把真实密码写进准备提交到 GitHub 的文件。JWT 签名密钥也应按项目配置从环境变量取得。

两类文件的分工是：

- `pom.xml`：构建项目需要哪些库、使用哪些构建配置。
- `application.properties`：程序启动后按什么参数运行。

串起来就是：**`pom.xml` 声明 MySQL 驱动 → Maven 准备驱动 → Spring Boot 读取数据库配置 → 后端通过驱动连接 MySQL。**

### 测试

`@SpringBootTest` 会启动应用上下文。现有两个测试分别检查应用能加载，以及 `UserMapper.countUsers()` 查询不抛异常；后者需要数据库可连接且表存在。**这不等于注册、登录、权限的所有分支都有自动化测试。** 浏览器联调补充了此前的账户基础流程；本次工作区里的统一响应和管理员权限仍需单独测试。[Spring Boot 测试说明](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html)

### Git

按“工作区 → 暂存区 → 本地提交 → GitHub”的顺序理解：

1. `git status --short`：看哪些文件被修改（`M`）或尚未跟踪（`??`）。
2. `git add <文件>`：选择这一次提交包含什么；它本身不创建提交。`git add .` 会暂存当前目录及子目录中的改动；单独写 `git add` 不会自动暂存全部文件。
3. `git diff --cached --check`：可选，检查已暂存内容中的空白等问题。`git diff --cached --stat` 也是可选的，用来概览已暂存文件。
4. `git commit -m "说明"`：把暂存内容固定为**本地**版本。
5. `git push`：把本地新提交上传到已关联的远程分支。`origin` 是远程仓库的常用简称，`main` 是分支名；出现 `ahead 1` 表示本地比对应远程分支多一个提交。

不要把真实数据库密码、JWT 密钥、构建输出或 IDEA 本地配置加入提交。按项目阶段整理和提交成果，文档也在阶段完成后核对更新。参考 [Git 官方：记录更改](https://git-scm.com/book/en/v2/Git-Basics-Recording-Changes-to-the-Repository)和[远程仓库](https://git-scm.com/book/en/v2/Git-Basics-Working-with-Remotes)。

## 9. 用自己的项目回答八股：自测题

| 问题 | 应能结合项目答出的要点 |
| --- | --- |
| IoC 和 DI 有什么关系？ | Spring 管理 Bean 是 IoC；通过构造方法把 `UserService` 交给 Controller 是 DI。 |
| Spring Boot 为什么引入依赖后能减少手动配置？ | Starter 提供依赖，自动配置根据类路径、配置和条件创建合适的基础 Bean；自己的业务 Bean 仍要被扫描。 |
| `@` 注解和 `//` 注释有什么区别？ | 注解可由框架读取并影响处理方式；注释是给人看的说明。 |
| `@RequestBody` 和 `@Valid` 分别做什么？ | 前者读取 JSON 请求体；后者触发字段约束校验。 |
| 为什么 `/api/users/me` 不要求存在 `api` 文件夹？ | `/api/users/me` 是 HTTP 路径，由 Controller 的映射注解处理，不是 Java 文件路径。 |
| 用户为什么不能直接通过 `UserAccount.setNickname()` 保存资料？ | 用户只能发起 HTTP 请求；setter 仅改变内存中的对象，保存数据库需要 Mapper 执行更新 SQL。 |
| 为什么 `UserMapper` 没有手写实现类还能调用？ | MyBatis 运行时创建代理对象，Spring 将其注入 `UserService`。 |
| `#{username}` 与直接拼 SQL 有什么区别？ | 前者绑定预编译参数；直接拼接不可信输入可能产生 SQL 注入。 |
| 注册前已查重，为什么还要唯一索引？ | 并发请求可能同时查到“不存在”；数据库写入约束是最终防线。 |
| 当前密码与 JWT 分别负责什么？ | 本地测试密码直接保存并用于登录比对；JWT 证明后续请求的身份。 |
| 为什么旧账号的密码无法直接展示？ | 原密码只生成了 BCrypt 单向摘要；若采用重建表方案，旧账号需要重新注册。 |
| JWT 为什么不能存放密码？ | JWT 载荷通常可以被解码查看；签名防篡改，不负责加密内容。 |
| 401 和 403 有什么区别？ | 401 关注身份凭证无效或缺失；403 关注身份已确认但权限不足。 |
| `pom.xml` 与 `application.properties` 有什么区别？ | 前者告诉 Maven 如何构建及引入依赖；后者提供程序运行时的配置。 |
| `@SpringBootTest` 通过代表什么？ | 应用上下文和当前测试覆盖的操作可运行；不代表所有业务路径都正确。 |
| `git add`、`commit`、`push` 有什么区别？ | 选择内容、建立本地提交、上传远程，分别发生在不同步骤。 |
| 为什么浏览器访问 `localhost:8080` 曾被拒绝？ | 当时没有服务监听该端口；请求还没进入 Controller，不能当作接口返回 404。 |

复习方法：先遮住右栏，用自己的话回答；再打开当前代码指出对应类、方法或 SQL。说不出代码位置时，说明还需要把概念与实践连起来。

## 10. 开发中的扩展：统一响应、异常处理与管理员权限

本节讲解的是**当前工作区已有、但尚未完成验收**的代码。可以用它学习设计思路，面试或项目总结中暂时不能说“已完整验证并上线”。

### 10.1 为什么要统一响应

原先每个 Controller 可以直接返回各自的对象，前端需要知道每种接口的不同结构。工作区新增 `ApiResponse<T>`，统一为：

```json
{
  "code": 200,
  "message": "查询成功",
  "data": {}
}
```

`T` 是泛型参数，表示 `data` 的实际类型由调用处决定：注册和资料接口可以放 `UserProfile`，登录接口可以放 `LoginResponse`。失败时通常没有业务数据，`data` 为 `null`。

HTTP 状态码与 JSON `code` 不应混淆。HTTP 状态码让浏览器和工具判断请求是否成功；响应体中的 `code` 是应用自己定义的数据。当前实现使用相应 HTTP 状态值填写 `code`，还需要通过接口验证两者是否一致。前端 `app.js` 的 `api()` 函数读取最外层 JSON，成功时返回 `payload.data`，错误时优先使用后端的 `message`。

**面试追问：** 为什么已经有 HTTP 状态码，还要有统一响应？可以回答：统一结构让业务数据和提示的读取方式一致，但不能只返回 HTTP 200 再把错误藏在 `code` 中；客户端和监控仍应能从 HTTP 状态判断请求结果。

### 10.2 异常为什么分两处处理

`ApiExceptionHandler` 使用 `@RestControllerAdvice` 和 `@ExceptionHandler` 集中处理进入 Spring MVC 后抛出的异常。例如：

- `@Valid` 参数校验失败，返回 400。
- 无法解析请求 JSON，返回 400。
- 业务代码抛出 `ResponseStatusException`，保留其指定的状态，例如 404 或 409。
- 未预期的异常在日志里记录详情，给客户端返回简短的 500 提示。

Spring Security 的认证和访问拒绝可能发生在请求到达 Controller **之前**，因此另有 `SecurityJsonHandler` 处理安全过滤链中的 401 和 403。两种处理位置不同，不能简单认为所有错误都会先进入 Controller Advice。

可以用“请求走到哪一层”解释：没有有效身份时在安全过滤链被拒绝，属于 401；身份有效、但当前角色没有操作权限时属于 403。最终响应仍要以实际接口调用验证。

### 10.3 当前管理员权限怎样判断

工作区新增 `@EnableMethodSecurity`，并在 `AdminUserController` 的方法上使用：

```java
@PreAuthorize("@accountAuthorization.isAdmin(authentication)")
```

调用管理员接口前，Spring Security 执行这段权限表达式。`AccountAuthorization` 从已验证 JWT 的 `subject` 取得用户 ID，交给 `RoleMapper` 查询 `app_user.role`，只有数据库返回 `ADMIN` 时才允许继续执行。

这里有两个容易混淆的角色概念：账户的 `ADMIN` 是数据库中的业务角色；JWT 在此代码中主要证明用户 ID，并未把角色作为当前授权的唯一依据。查询数据库角色意味着角色更新后，旧的未过期 JWT 在后续请求中也会按新角色判断，但会增加一次数据库查询；这一行为仍需通过实际测试确认。

`AdminUserService` 负责检查角色只能为 `USER` 或 `ADMIN`，并根据更新行数判断指定用户是否存在。Controller 的 `@Valid` 和业务层检查有不同作用：前者拦截普通 HTTP 输入，后者也保护从其他调用路径进入业务方法时的规则。

工作区 SQL 给新建的 `app_user.role` 设置默认值 `USER`，没有自动创建管理员账号。已有数据库也不会因为重新运行 `CREATE TABLE IF NOT EXISTS` 就获得 `role` 列。管理员账号如何在受控测试环境中建立、旧表如何迁移，都应在实际验收时明确记录。

### 10.4 需要什么证据才能写“已完成”

至少核对真实数据库结构，并实际验证：

1. 匿名请求受保护接口返回 401。
2. 普通用户访问管理员接口返回 403。
3. 管理员查询用户数成功。
4. 管理员修改指定用户角色成功；不存在的用户得到 404，非法角色得到 400。
5. 角色变化后再次访问管理员接口，观察权限是否按数据库当前值变化。
6. 注册、登录、个人资料接口及账户页面能正确读取新的 `{code, message, data}` 响应。
7. 前后端对注册密码的长度规则一致。

记录所用命令、请求、HTTP 状态、响应和测试结果后，再把本节状态从“开发中”改为“已验收”。当前原有两个 Maven 测试并不覆盖这些分支。