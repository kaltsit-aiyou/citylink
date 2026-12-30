# 从项目现象定位小林 Coding 原题与原理

从[后端面试题汇总](https://xiaolincoding.com/interview/)确定常见问法，按下表选择相关入口。读到具体小节，检查正文与项目版本。站点改版时用 `site:xiaolincoding.com 关键词` 找新地址。只引用实际读到并用上的页面。

| 项目证据 | 要推导的因果关系 | 题目和深读入口 |
| --- | --- | --- |
| 去重、分组、对象作键、回调 | 相等的定义如何影响查找，冲突如何处理，类型和运行时行为如何关联 | [Java 基础](https://xiaolincoding.com/interview/java.html)、[集合](https://www.xiaolincoding.com/interview/collections.html) |
| 共享变量、并发更新、异步任务 | 哪些读写能交错，谁能看到结果，原子操作覆盖到哪里，等待占用什么资源 | [并发](https://xiaolincoding.com/interview/juc.html)、[图解系统](https://xiaolincoding.com/os/) |
| 对象分配、长期引用、停顿 | 从引用关系推导存活与回收，区分可能原因和有日志支持的结论 | [JVM](https://xiaolincoding.com/interview/jvm.html) |
| Bean 代理、事务、回调 | 哪次调用经过代理，连接和事务由谁管理，提交、回滚、提交后失败各影响什么 | [Spring](https://xiaolincoding.com/interview/spring.html)、[事务与 MVCC](https://xiaolincoding.com/mysql/transaction/mvcc.html) |
| SQL、表结构、分页与排序 | 记录怎样放进页，索引如何定位，是否回表，谓词和排序怎样影响扫描范围，怎样用执行计划核实 | [MySQL 八股](https://xiaolincoding.com/interview/mysql.html)、[索引](https://xiaolincoding.com/mysql/index/index_interview.html)、[图解 MySQL](https://xiaolincoding.com/mysql/) |
| 热点、空结果、集中失效、并发回填 | 哪些请求打到数据库，谁能回填，怎样识别持有者，旧数据何时仍可见 | [Redis 八股](https://xiaolincoding.com/interview/redis.html)、[图解 Redis](https://xiaolincoding.com/redis/)、[缓存问题](https://xiaolincoding.com/redis/cluster/cache_problem.html)、[锁](https://xiaolincoding.com/redis/module/setnx.html)、[缓存一致性](https://xiaolincoding.com/redis/architecture/mysql_redis_consistency.html) |
| HTTP 接口、连接池、超时、慢调用 | 区分请求与连接，沿实际等待点解释缓冲、阻塞、调度或 I/O 多路复用 | [网络八股](https://xiaolincoding.com/interview/network.html)、[图解网络](https://xiaolincoding.com/network/)、[操作系统八股](https://xiaolincoding.com/interview/os.html)、[图解系统](https://xiaolincoding.com/os/) |
| 持久化事件、重试、消息消费 | 标出提交、投递、执行和确认的位置，推导重复、遗漏、乱序与幂等。区分本地任务表和消息中间件 | 面试题汇总中的消息队列、分布式、场景题，结合实际组件文档 |

## 深度示范

以下用假设时序演示推导方法。重新读取目标实现后再决定是否适用。

**同一个热点键过期，已经互斥，为什么拿到锁还要查缓存？**

锁键记录当前谁有权重建，数据键记录结果是否可用。拿到前者无法告诉你后者在等待期间有没有变化。假设 A、B 起初都没查到数据，B 在第一次申请锁之前暂停。

| 时刻 | 请求 A | 请求 B | 数据键 / 锁键 |
| --- | --- | --- | --- |
| 1 | 首次未命中 | 首次未命中后暂停 | 无 / 无 |
| 2 | 获锁，复查未命中，查库 | 暂停 | 无 / A |
| 3 | 写入数据，再释放锁 | 暂停 | 有 / 无 |
| 4 | 完成 | 恢复，获锁，复查后返回 | 有 / B，随后释放 |

删去第 4 步的复查，B 依然能成功获锁，却会再查一次数据库。两次查询甚至没有并行。互斥限制同时进入，复查消除过时判断导致的串行重复工作。若等待方可超时绕过锁或持有者租期届满，仍可能重复查库。令牌比对再删除保护锁的归属，不能阻止过期持有者继续写数据。

**怎样验证**　在隔离测试中用可控暂停点固定上述顺序，计数数据加载次数。保持键未过期且写入成功，比较有无复查时的预期次数 1 与 2。不要用一次测试推断所有时序。

**换题自测**　如果 B 每次等待醒来都会读缓存，获锁后的复查能省吗？先找 B 最后一次读取与下一次申请锁之间能插入哪些动作，再回答。
