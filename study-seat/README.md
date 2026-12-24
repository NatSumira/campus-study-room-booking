# 拾光自习 — 校园自习室预约系统

本地课程项目。示例自习室、账号和预约数据只用于演示。系统绑定 127.0.0.1，未接入学校身份系统。时间按 Asia/Shanghai 计算。

## 1. 从源码构建

使用 JDK 17 或 21、Maven 3.9、Node.js 22.12+ 或 24。先在项目根目录依次执行以下命令。首次构建需要联网获取依赖。可用 java -version 和 mvn -version 确认两者均使用正确的 JDK。

```
cd web
npm ci
npm run build
cd ..
mvn clean package
java -jar target/seat-1.0.jar
```

看到 Started Application 后访问 http://127.0.0.1:18268/ 。默认使用当前工作目录 data/ 下的 H2 文件库，重启保留数据。学生 student / Study1234，管理员 admin / Admin1234。仅供本机演示，勿用于公开服务。关闭时按 Ctrl+C。附带的演示包已经完成上述构建。

开发前端时，保持后端运行，在 web/ 中运行 npm run dev，打开 Vite 输出的地址。/api 由 Vite 代理至本机 18268。前端修改后，重新 build 并执行 mvn clean package 才能更新 JAR。

## 2. 切换到 MySQL 8

建议新建专用空库，不与其他项目共用。用具备建库权限的账号执行以下语句，替换示例密码。本机测试可按实际环境设置主机和端口。

```sql
CREATE DATABASE study_seat CHARACTER SET utf8mb4;
CREATE USER 'seat_app'@'localhost' IDENTIFIED BY 'REPLACE_WITH_DB_PASSWORD';
GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON study_seat.* TO 'seat_app'@'localhost';
```

在 PowerShell 项目根目录执行以下命令，先替换两处密码。管理员密码需 8 至 64 位可打印英文字符，不含空格。系统仅在首次创建管理员时使用它。

```powershell
$env:DB_USER='seat_app'
$env:DB_PASSWORD='REPLACE_WITH_DB_PASSWORD'
$env:DB_HOST='127.0.0.1'
$env:DB_PORT='3306'
$env:SEAT_ADMIN_PASSWORD='REPLACE_WITH_ADMIN_PASSWORD'
java -jar target/seat-1.0.jar --spring.profiles.active=mysql
```

建表和索引由 Hibernate 根据 Models.java 自动生成。MySQL 模式初始化 admin 和三间教室，学生需自行注册。H2 与 MySQL 数据独立。若仅使用演示包，可在其目录将命令中的 target/seat-1.0.jar 改为 seat-1.0.jar。

## 3. 代码定位

- web/App.vue 负责会话、日期时段切换、选座、历史和管理界面。style.css 负责桌面和窄屏布局。
- src/main/java/edu/study/Security.java 配置表单登录、路由授权及 BCrypt。Api.java 定义请求对象、参数校验及异常响应。
- StudyService.java 负责预约事务、停用保护、个人归属校验、时限清理和统计。Models.java 定义实体、约束、时段与状态变更。Seed.java 在空库创建示例数据。
- application.properties 配置本地演示，application-mysql.properties 配置 MySQL。不要提交实际密码、data/、编译产物或本机配置。

## 4. 测试与复现

mvn test 执行 5 个时间和状态单元测试。另可在专用测试库启动应用后运行 python check.py（Python 3.10+，仅标准库）。该脚本会创建 12 个随机学生账号、写入并取消预约，保留历史。要求至少两间开放教室，第一间明天上午有空位，第二间对应座号也为空。仅在测试实例执行。

脚本在每个会话登录后重新获取 CSRF 令牌。屏障同步 12 个线程，检查同一座位只有一次成功，再检查跨教室冲突、越权取消、提前签到、重复取消和重新预约。最后预热 5 次，串行请求 100 次，输出中位数、P95 和最大耗时。硬件和数据规模会影响结果。

## 5. 业务规则

从今天起可选 7 个自然日，上午 08–12 时、下午 13–17 时、晚间 18–22 时。开场前 15 分钟开始签到，满 15 分钟截止。未签到自动失约。开场后的新预约直接进入使用中。取消、结束、失约均释放座位并保留历史。页面每 30 秒刷新，服务端约每 60 秒检查过期记录，查询和下单也执行检查。

管理员可增设与启停自习室，有有效预约时禁止停用。管理端的开放座位是当前启用房间总容量，当日预约不含已取消，签到数含已完成，统计按预约日期归属。一个座位释放后可被多次预约，因此预约笔数不能直接当作上座率。

## 6. 发布源码

仅将本源码目录提交到自己的 GitHub 或 Gitee 仓库。确认教师具备读取权限，将仓库主页地址填到报告末尾。运行版、个人信息和数据库均无需放进代码仓库。
