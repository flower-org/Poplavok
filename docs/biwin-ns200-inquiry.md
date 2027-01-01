# BIWIN NS200 技术咨询 / Technical inquiry

**收件人 / To** <sales@biwin.com.cn>

**邮件主题 / Subject** 佰维 NS200 同步写入性能及异常掉电数据持久性 / BIWIN NS200 synchronous write performance and power-loss durability

## 中文

尊敬的佰维存储技术团队：

您好！

我们近期正在为一个分布式数据库及工作流执行集群评估多款 NVMe 固态硬盘。贵公司的 NS200 在测试中表现出色，尤其是同步写入延迟非常低。

本次测试的产品及环境如下：

- 产品型号：BIWIN NS200 512 GB
- 主控芯片：慧荣（Silicon Motion）SM2263EN
- 固件版本：52AAT8KA
- 操作系统：Debian Linux 13
- 文件系统：ext4

| 测试项目 | 实测结果 |
|---|---:|
| 4 KiB 同步写入平均延迟（关闭 APST） | 24.5 微秒 |
| 初始连续写入速度 | 1,717 MB/s |
| 连续写入约 70 GiB 后的持续写入速度 | 403 MB/s |

此外，我们还进行了两次物理断电测试。测试程序每写入一条 4 KiB 记录，便调用一次 `fdatasync()`，成功返回后才向另一台独立计算机发送写入确认信息。两次断电测试均保留了原有的 APST 设置。

两次测试中，独立计算机共收到 53,441 条写入确认信息，其中第二次测试是在持续高强度写入压力下进行的。重新上电后，我们对这些记录逐条进行了校验，未发现任何数据丢失或损坏。

贵公司[官方网站上的 NS200 产品规格](https://www.biwin.com.cn/product/detail/58)将“掉电保护”一栏标注为“-”。我们希望向贵公司的研发及固件工程团队请教以下几个问题。

1. **数据持久性保证**  
   在固件版本 52AAT8KA 下，NVMe FLUSH 命令及带有 FUA（Force Unit Access）标志的写入命令成功完成时，是否可以保证相应的用户数据及恢复这些数据所需的地址映射元数据均已持久化至非易失性存储介质？

2. **低延迟写入机制**  
   该型号是否通过模拟 SLC（pseudo-SLC）缓存技术来实现如此低的同步写入延迟？

3. **外部 DRAM 缓存机制**  
   外部 DRAM 缓存在写入确认过程中具体承担什么作用？同步写入命令成功返回时，是否仍有已确认的用户数据仅保存在易失性缓存中？

4. **异常掉电时的元数据保护**  
   发生意外断电时，固件采用何种机制保护闪存转换层（FTL）的地址映射表及其他关键元数据？

5. **固件限制**  
   当前固件版本是否存在已知的、可能影响高频同步写入及数据库事务持久性的限制或问题？是否有更新的固件版本可供使用？

6. **数据库应用场景**  
   贵公司是否推荐将该型号用于对事务持久性及数据完整性有严格要求的数据库工作负载？

我们理解，两次物理断电测试的样本量有限，无法构成完整的数据持久性认证。鉴于该产品在测试中表现出的同步写入性能，我们希望在做出部署决策之前，进一步了解其底层技术实现及可靠性保证。

如有需要，我们非常愿意向贵公司的研发团队提供详细的测试方法、测试环境及原始测量数据，以供技术分析和交流。

烦请将此邮件转交给负责该产品的主控及固件研发工程师。

感谢贵团队的时间和技术支持，期待您的回复！

此致  
敬礼！

[Your name]

---

## English

Dear BIWIN Engineering Team,

We have been evaluating several NVMe SSDs for a distributed database and workflow execution cluster. Your NS200 stood out for its exceptionally low synchronous write latency.

We tested the following configuration.

- Model — BIWIN NS200 512 GB
- Controller — Silicon Motion SM2263EN
- Firmware — 52AAT8KA
- Operating system — Debian Linux 13
- Filesystem — ext4

| Test | Result |
|---|---:|
| Mean 4 KiB synchronous write latency with APST disabled | 24.5 µs |
| Initial sequential write throughput | 1,717 MB/s |
| Sustained write throughput after approximately 70 GiB | 403 MB/s |

We also performed two sudden physical power cuts with the original APST setting. After writing each 4 KiB record, the test program called `fdatasync()` and sent an acknowledgment to an independent computer only after the call returned successfully.

The independent computer received 53,441 acknowledgments across the two tests. The second power cut occurred under sustained heavy write pressure. After each restart, we verified every record for which the independent computer had received an acknowledgment. All matched byte for byte.

The [NS200 specifications on your website](https://www.biwin.com.cn/product/detail/58) show a dash in the power-loss protection field. We would appreciate your engineering team's guidance on the following questions.

1. **Durability guarantees**  
   With firmware 52AAT8KA, does successful completion of an NVMe FLUSH command or a write with Force Unit Access (FUA) guarantee that the corresponding user data and the mapping metadata needed to recover it have reached nonvolatile storage?

2. **Low write latency**  
   Does the controller use pseudo-SLC NAND caching to achieve such low synchronous write latency?

3. **External DRAM**  
   What role does external DRAM play in write acknowledgment? When a synchronous write completes successfully, can any acknowledged user data still reside exclusively in volatile memory?

4. **Metadata protection**  
   How does the firmware protect flash translation layer (FTL) mapping tables and other critical metadata during unexpected power loss?

5. **Firmware limitations**  
   Are there any known limitations in this firmware version affecting frequent synchronous writes or database transaction durability? Is a newer firmware version available for this drive?

6. **Database workloads**  
   Would BIWIN recommend this model for database workloads with strict transaction durability and data integrity requirements?

We recognize that two power interruptions provide limited evidence. Given the drive's impressive synchronous write performance, we would like to understand its design and reliability guarantees before making a deployment decision.

We would be happy to share our test methodology, environment details and raw measurements. Please forward this inquiry to the controller and firmware engineers responsible for this model.

Thank you for your time and technical assistance.

Kind regards,  
[Your name]
