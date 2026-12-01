# CityLink 技术学习与八股复盘

- 文档版本：V0.1
- 对应项目蓝图：阶段 1——工程搭建与用户系统
- 记录日期：2026-11-25
- 补充日期：2026-12-01
- 范围：当前**已经使用**的技术，以及与代码直接相关的后端面试知识
- 更新原则：开发过程中记录疑问；每完成一个项目阶段，核对实际代码、补充学习内容，再统一更新本文件。计划使用但尚未引入的技术，不写成“已经掌握或实现”。

## 1. 先记住一条完整调用链

以“登录后查看个人资料”为例：

**浏览器页面 → JavaScript `fetch` 请求 → HTTP → Spring Security 检查 JWT → Spring MVC 的 `UserController` → `UserService` → MyBatis 的 `UserMapper` → JDBC 数据库连接 → MySQL `app_user` 表 → JSON 响应 → JavaScript 更新页面。**

学习八股时，先问“这个概念位于调用链的哪一段”，再回答“它解决了什么问题”。这样能把理论和自己写过的代码连起来。

### 启动项目和处理请求是两件事

启动项目时，`BackendApplication` 启动 Spring Boot。应用读取 `application.properties`，创建和配置 Controller、Service、Mapper、安全过滤链等组件，然后开始监听端口。**这些类不是按 IDEA 左侧目录从上到下依次执行的。**

用户打开网站后，Spring Boot 提供 `static` 中的页面和 JavaScript。用户点击注册、登录或保存资料时，JavaScript 才会向后端发送 HTTP 请求。`/api` 是请求网址的一部分，不要求项目里存在同名 Java 文件夹；即使 `api` 文件夹为空，已有 Controller 仍能处理相应路径。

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
| BCrypt、JWT | 保存并核对密码摘要；登录后签发、验证身份令牌 | `UserService`、安全配置 |
| MyBatis、JDBC | 将 Java 方法与 SQL 连接起来，并访问数据库 | `UserMapper` |
| MySQL 8 | 持久保存账号和个人资料，用唯一约束防止重名 | `app_user` 表 |
| HTML、CSS、JavaScript | 展示注册、登录、资料页面，并调用 `/api` 接口 | `static` 目录中的页面与资源 |
| JUnit 5、Spring Boot Test | 检查应用能启动、Mapper 能查询数据库 | `BackendApplicationTests` |
| Git、GitHub | 记录阶段成果，并把本地提交同步到远程仓库 | `git status`、`git commit`、`git push` |

本阶段**没有实际引入** Redis、Kafka、Elasticsearch、微服务、Vue 或 Nginx。它们出现在长期蓝图中，不应在介绍当前项目经历时说成已实现。

## 3. 从浏览器到 Controller：HTTP 与计算机网络

浏览器访问 `http://localhost:8080` 时，`localhost` 指这台电脑，`8080` 是后端监听的端口。如果后端没有启动，浏览器可能显示“连接被拒绝”；这意味着尚未建立到应用的连接，不等于 Controller 返回了 404。

当前接口对应关系：

| 操作 | HTTP 请求 | 成功结果 |
| --- | --- | --- |
| 注册 | `POST /api/auth/register` | `201 Created` |
| 登录 | `POST /api/auth/login` | `200 OK`，返回令牌 |
| 查看资料 | `GET /api/users/me` | `200 OK`，返回资料 |
| 修改资料 | `PUT /api/users/me` | `200 OK`，返回更新后的资料 |

例如，用户点击“保存修改”后，页面中的 JavaScript 会发送 `PUT /api/users/me`，请求体中放入昵称和头像地址。`/api/users/me` 是 **HTTP 路径**，不是要求 Java 项目存在 `api/users/me` 文件夹。Spring MVC 根据 Controller 上的路径注解找到处理方法。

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

`UserAccount` 表示后端内存中的一条账户数据，包含 `id`、`username`、`passwordHash`、`nickname`、`avatarUrl`。MyBatis 查询数据库后，需要将结果映射为 Java 对象；这个类提供的 `set...()` 方法可用于填入属性。业务代码通过 `get...()` 读取属性。

网站用户**不能直接调用**这个 Java 类。例如用户修改昵称，是浏览器发出请求，后端验证身份并调用 Mapper 执行更新 SQL。单独调用 `setNickname()` 只改变内存中的对象，**不会自动把修改保存到数据库**。

结合 [小林 Coding：Spring 面试题](https://xiaolincoding.com/interview/spring.html) 复习 IoC、Bean、构造注入、自动配置和 Spring MVC；Java 语法可结合其 [Java 基础面试题](https://xiaolincoding.com/interview/java.html)。项目中的构造注入也可对照 [Spring 官方说明](https://docs.spring.io/spring-framework/reference/7.0/core/beans/dependencies/factory-collaborators.html)。

## 5. Spring MVC：请求为什么能变成 Java 对象

`@RequestMapping("/api/auth")` 给 `AuthController` 设置共同路径，`@PostMapping("/login")` 指定具体的 POST 路径；两者合起来就是 `POST /api/auth/login`。`@RequestBody` 把请求体中的 JSON 读成 Java 请求对象；`@Valid` 触发字段上的校验注解。校验不通过时，请求不应继续执行正常注册逻辑。

### `AuthController`：注册和登录

注册请求进入 `register()` 后，`RegisterRequest` 接收用户名、密码。`@NotBlank` 要求不是空白内容，`@Size` 限制长度，`@Pattern` 限制用户名使用英文字母、数字和下划线。Controller 调用 `UserService.register()`；成功时使用 `ResponseEntity` 返回用户资料和 **201 Created**。

登录请求进入 `login()` 后，`LoginRequest` 接收用户名、密码。Controller 调用 `UserService.login()` 获得令牌，再以 `LoginResponse` 返回 `accessToken`、`tokenType` 和 `expiresIn`。这里返回的 `7200` 秒是告诉客户端的有效时长；`UserService` 生成令牌时也设置了对应的到期时间。

### `UserController`：查看和修改自己的资料

`@RequestMapping("/api/users")` 与 `@GetMapping("/me")` 合起来是 `GET /api/users/me`。`@AuthenticationPrincipal Jwt jwt` 让 Spring 把已通过安全检查的 JWT 提供给方法。项目把用户 ID 放在 JWT 的 `subject` 中，因此 `jwt.getSubject()` 得到用户 ID 字符串，再由 `Long.parseLong(...)` 转为数字，交给 `UserService.getProfile(id)`。

`@PutMapping("/me")` 对应 `PUT /api/users/me`。它同样从 JWT 取得当前用户 ID，用 `@RequestBody` 读取要修改的资料，并由 `@Valid` 检查：

- `nickname` 使用 `@NotBlank` 和 `@Size(max = 50)`：不能是空白，最多 50 个字符。
- `avatarUrl` 使用 `@Size(max = 512)`：最多 512 个字符；未标记 `@NotBlank`，可以不填。

**要修改哪个用户，由已验证 JWT 中的用户 ID 决定，不由浏览器在请求体里随意指定。**

Controller 应负责接收请求、选择返回状态和调用业务层；注册规则、密码核对、资料修改等放在 `UserService`。注册和资料接口返回的 `UserProfile` 只包含 ID、用户名、昵称和头像地址，不包含 `passwordHash`。这里要记住：**数据库对象有什么字段，不代表接口就应该把这些字段全部返回给浏览器。**

## 6. 登录与授权：密码、JWT、安全规则

### BCrypt：保存和核对密码

注册时，`UserService` 使用 `PasswordEncoder` 生成 BCrypt 密码摘要，数据库保存 `password_hash`，不保存明文密码。摘要是根据原密码计算出的核对数据，**不是可以解密取回原密码的文本**。BCrypt 会使用随机盐，因此同一个密码多次生成的摘要也可能不同；登录时用 `matches(输入密码, 已保存摘要)` 判断是否匹配。

当前代码按 UTF-8 **字节数**检查密码不超过 72 字节，以符合所用 BCrypt 实现的输入限制。字节数与字符数不总相同，例如中文字符通常占多个 UTF-8 字节。

`UserService.login()` 先查询用户名，再核对密码。用户名不存在时，也使用事先准备的 `dummyHash` 做一次模拟核对，以减少通过响应时间猜测用户名是否存在的可能。用户名不存在或密码错误时，都返回相同的“用户名或密码错误”提示和 401。

### JWT：让后续请求证明登录身份

登录成功后，`UserService` 生成 JWT。JWT 通常由**头部、载荷、签名**三段组成：

```text
头部.载荷.签名
```

当前令牌包含签发者、用户 ID、签发时间和到期时间。用户 ID 放在 `subject`；签名算法为 HS256；实际到期时间由生成令牌时设置为签发后的 **7200 秒**。

客户端访问 `/api/users/me` 时携带 `Authorization: Bearer <令牌>`。安全过滤链验证签名和有效期；验证成功后，Controller 才从令牌的 `subject` 取得用户 ID。**签名用于检查令牌是否被篡改，不等于加密**；JWT 载荷不应存放密码等秘密。

这也解释了为什么一个网站使用一段时间后可能要求重新登录：身份凭证过期了。不过，“固定时间到期”和“长时间无操作才到期”是两种不同规则；当前 JWT 使用的是从签发时间算起的固定有效期。

当前安全规则允许匿名读取首页与静态资源、访问注册和登录接口；个人资料接口需要有效令牌。页面把令牌放在当前标签页的 `sessionStorage`，刷新页面仍可读取；退出登录会删除本地令牌。当前没有服务端令牌撤销功能，因此“点击退出”并不等于已复制出去的令牌立即失效。

BCrypt 与 JWT 解决的问题不同：**BCrypt 保护数据库中保存的密码；JWT 让后续请求证明用户身份。** 两者都不只涉及 `auth` 文件夹：密码核对和令牌生成发生在 `UserService`，账户数据涉及 `UserAccount`、`UserMapper` 和 MySQL，安全规则则涉及安全配置。

结合 [Spring Security 官方 JWT 文档](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) 理解 Bearer 请求头、签名验证和身份信息。以后如改用 Cookie 登录，应重新审视当前的 CSRF 配置。

## 7. MyBatis、MySQL：数据为什么可靠

`UserMapper` 上的 `@Mapper` 让 MyBatis 识别接口。`@Select`、`@Insert`、`@Update` 指定 SQL；`@Param` 将方法参数命名。`#{username}` 会把值作为预编译 SQL 的参数绑定，不能把用户输入直接拼到 SQL 文本里。查询中的 `AS passwordHash`、`AS avatarUrl` 用于把数据库列名对应到 Java 属性名。[MyBatis 官方参数说明](https://mybatis.org/mybatis-3/sqlmap-xml.html)

### 为什么没有 `implements UserMapper`

`UserMapper` 是接口，但项目中不需要手写一个 `class ... implements UserMapper`。MyBatis 在运行时创建实现该接口的**代理对象**，Spring 再把它注入 `UserService`。因此业务代码可以直接调用 `userMapper.findById(id)` 等方法；代理对象负责找到对应 SQL、访问数据库，并将结果映射为 `UserAccount`。

```text
UserService 调用 UserMapper 接口方法
→ MyBatis 代理对象执行对应 SQL
→ MySQL 返回结果
→ MyBatis 映射成 UserAccount
→ UserService 继续处理
```

`app_user` 表的关键设计：

- `id`：自增主键，用于稳定标识用户。
- `username`：非空，且具有唯一索引 `uk_app_user_username`。
- `password_hash`：保存密码摘要。
- `nickname`、`avatar_url`：个人资料；头像地址可以为空。
- `created_at`、`updated_at`：记录创建和修改时间。

注册前用 `countByUsername` 查询，可以尽早给出提示；**最终防重仍依赖数据库唯一约束**。因为两个人同时注册相同用户名时，二者都可能先查到“尚未存在”，只有数据库约束能在写入时阻止重复。代码捕获重复键异常并转换为业务响应。

`UserService` 的几个方法可以这样记：

| 方法 | 主要流程 |
| --- | --- |
| `register()` | 检查密码长度 → 查询用户名 → 生成密码摘要 → 插入用户 → 返回不含摘要的资料 |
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

`@SpringBootTest` 会启动应用上下文。现有两个测试分别检查应用能加载，以及 `UserMapper.countUsers()` 查询不抛异常；后者需要数据库可连接且表存在。**这不等于注册、登录、权限的所有分支都有自动化测试。** 浏览器联调补充了真实用户流程，后续阶段应逐步增加针对业务规则的测试。[Spring Boot 测试说明](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html)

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
| BCrypt 与 JWT 各解决什么问题？ | BCrypt 用于密码摘要与核对；JWT 表示并验证登录身份。两者不能互相替代。 |
| 为什么同一密码可能生成不同的 BCrypt 摘要？ | BCrypt 使用随机盐；登录时仍可用 `matches` 核对。 |
| JWT 为什么不能存放密码？ | JWT 载荷通常可以被解码查看；签名防篡改，不负责加密内容。 |
| 401 和 403 有什么区别？ | 401 关注身份凭证无效或缺失；403 关注身份已确认但权限不足。 |
| `pom.xml` 与 `application.properties` 有什么区别？ | 前者告诉 Maven如何构建及引入依赖；后者提供程序运行时的配置。 |
| `@SpringBootTest` 通过代表什么？ | 应用上下文和当前测试覆盖的操作可运行；不代表所有业务路径都正确。 |
| `git add`、`commit`、`push` 有什么区别？ | 选择内容、建立本地提交、上传远程，分别发生在不同步骤。 |
| 为什么浏览器访问 `localhost:8080` 曾被拒绝？ | 当时没有服务监听该端口；请求还没进入 Controller，不能当作接口返回 404。 |

复习方法：先遮住右栏，用自己的话回答；再打开当前代码指出对应类、方法或 SQL。说不出代码位置时，说明还需要把概念与实践连起来。