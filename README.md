# 箱包企业 MES 系统启动与部署说明

## 环境

需要 JDK 19、Maven 3.9 和 MySQL 8.0。源码从根目录 pom.xml 导入 IDEA。仓库不包含构建好的 JAR，先运行 `mvn clean package`。服务器默认 8080，隔离验收默认 18080。数据库配置由 MES_DB_URL、MES_DB_USERNAME、MES_DB_PASSWORD 覆盖；请显式配置目标数据库和凭据。

## 直接复现完整验收

在解压目录打开普通 Windows PowerShell，确认 MySQL 服务处于 Running。替换下列 mysql.exe 路径和账号为本机实际值，按提示输入密码。账号需能创建隔离数据库。

```powershell
Get-Service -Name '*MySQL*'
mvn clean package
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Invoke-MesAcceptance.ps1 -MySqlExe 'mysql.exe' -MySqlUser root -MySqlPort 3306 -HttpPort 18080 -JarPath .\target\mes-experiment3-1.0.0.jar
```

脚本创建全新的 `mes_acceptance_*` 库，顺序初始化三份 SQL，启动 Java，执行同一批测试数据的 HTTP 调用和实际数据库对账。成功时打印 PASS，目录内保留 HTTP JSONL、数据库 TSV 和启动日志。脚本结束时停止它启动的 Java 进程，保留隔离库。若连接失败，先用 `mysql.exe --protocol=TCP -h 127.0.0.1 -P 3306 -u root -p` 区分连接与认证问题。若 18080 已被占用，可更换 HttpPort。

## 持续运行和源码构建

新开发库按以下顺序执行 SQL。第一个脚本创建 `mes_experiment3_new` 和基础样例。后两份在选中该库后各执行一次。

1. `sql/mes_experiment3_new_database.sql`
2. `sql/mes_phase2_foundation.sql`
3. `sql/mes_phase3_execution.sql`

`mes_experiment2.sql` 是历史实验脚本，包含重置语句。已有开发库先备份并核对已应用迁移。早期迁移如部分成功，检查实际表结构后从未执行的语句续跑。

```powershell
$env:MES_DB_URL = 'jdbc:mysql://127.0.0.1:3306/mes_experiment3_new?serverTimezone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true'
$env:MES_DB_USERNAME = 'root'
$env:MES_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
java -jar .\target\mes-experiment3-1.0.0.jar --server.address=127.0.0.1 --server.port=18080
```

开启另一个窗口访问 `Invoke-RestMethod http://127.0.0.1:18080/api/production-tasks`。用 `Ctrl+C` 停止前台进程。源码构建使用 `mvn clean package`。首次构建需要可访问 Maven 仓库或已配置完整依赖缓存。独立实库 JUnit 用例仅在设置 MES_PHASE3_INTEGRATION=true 时启用，并需要可丢弃的初始化数据库。

审核前为工序建立覆盖报工实际时间的工资规则。审核与工资计算同事务提交，规则缺失时保留报工待审核。standard_minutes 为该工单该工序的整批标准加工分钟，填报无需再乘工单数量。

接口见 [接口文档](API.md)。历史现场证据保留在本地，不包含在仓库中。

## 持续集成

GitHub Actions 在 push 和 pull request 时使用临时 MySQL 8 服务执行 Maven 测试及 HTTP 验收，测试报告和运行日志保存在对应运行的 artifacts 中。CI 测试数据库仅存在于该次运行的服务容器，不能作为持久数据存储。
