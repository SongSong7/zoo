# 本地开发环境搭建总结

## 整体架构

```
Mac 宿主机
│
├── Docker Desktop
│   ├── mysql8:3306        ← 模拟生产 MySQL
│   ├── redis:6379         ← 模拟生产 Redis
│   ├── nacos:8848         ← 模拟生产 Nacos 配置中心
│   ├── minio:9000         ← 模拟生产 OSS（对象存储）
│   │
│   └── kind 集群（K8s）
│       ├── control-plane   ← master 节点
│       ├── worker          ← 跑 zoo Pod
│       └── worker2         ← 空载
│
└── IntelliJ IDEA + kubectl ← 开发 & 操作
```

## 生产 vs 本地对照

| 组件 | 生产 | 本地模拟 |
|------|------|---------|
| 应用运行 | K8s Pod | kind Pod（hostNetwork） |
| 数据库 | RDS | Docker mysql8 容器 |
| 缓存 | Redis 实例 | Docker redis 容器 |
| 配置中心 | Nacos 集群 | Docker nacos 容器（standalone） |
| 对象存储 | 阿里云 OSS | Docker minio 容器 |
| 应用配置 | Nacos（zoo.properties） | application-k8s.properties |

应用代码里始终使用 K8s Service 名（`mysql`、`redis`、`nacos`、`minio`），通过 Endpoints 指向实际容器 IP：

```yaml
# 本地（容器在 kind 网络内的 IP）
Endpoints:
  mysql  → 172.20.0.5
  redis  → 172.20.0.6
  nacos  → 172.20.0.7
  minio  → 172.20.0.8

# 生产
Endpoints:
  mysql  → RDS VPC IP
  redis  → Redis VPC IP
  nacos  → 内网 Nacos IP
  minio  → 内网 OSS IP
```

## 项目演进过程

### 1. Spring Boot 版本降级

**问题**：项目用 Spring Boot 4.0.1，但 Spring Cloud Alibaba Nacos 最新版只支持 Spring Boot 3.x。

**解决**：
- Spring Boot 4.0.1 → 3.3.7
- Spring Cloud → 2023.0.4
- Spring Cloud Alibaba → 2023.0.3.3

**知识点**：选择 Spring Boot 版本时要考虑生态兼容性。Spring Boot 4.0.1 太新，很多中间件还没来得及适配。

### 2. Nacos 配置中心接入

**为什么用 Nacos？**
- 生产环境配置在 Nacos 中管理，本地也模拟同样方式
- 配置修改不需要重新部署，应用自动热刷新

**配置加载流程**：

```
应用启动 → 读 application.properties（spring.config.import）
        → 连接 Nacos（nacos:8848）
        → 拉取 demo1.properties
        → 合并本地 + 远程配置
        → 注册配置监听（后续修改自动生效）
```

**当前 k8s 环境下直接使用 `application-k8s.properties`，Nacos 为可选项**。如需用 Nacos 管理配置，在 Nacos 中创建 `zoo.properties` 即可。

**关键文件**：

`application.properties`（本地 IDE 启动用）：
```properties
spring.application.name=zoo
spring.config.import=nacos:zoo.properties
minio.endpoint=http://localhost:9000
```

`application-k8s.properties`（K8s 部署用）：
```properties
spring.datasource.url=jdbc:mysql://mysql:3306/zoo?serverTimezone=Asia/Shanghai
spring.datasource.username=root
spring.datasource.password=@Song5257
spring.data.redis.host=redis
minio.endpoint=http://minio:9000
minio.access-key=admin
minio.secret-key=admin123
minio.bucket=zoo
```

### 3. MySQL hostname 问题

**问题**：`application.properties` 里配的是 `mysql8`（Docker 容器名），但宿主机直接跑应用时不认识这个名字。

**原因**：

```
jdbc:mysql://mysql8:3306/demo1
              │      │      └── 数据库名（docker-compose 自动创建）
              │      └── 端口
              └── 主机名（Docker 容器名/Docker 网络名）

Docker 网络内：mysql8 可以解析（容器间通信）
宿主机上：mysql8 无法解析 → UnknownHostException
```

**解决**：宿主机用 `localhost`，Docker 网络内用容器名/Service 名。

**Docker Compose 网络通信**：compose 文件里 `services.mysql8` 定义后，同一 compose 网络内的容器可以直接用 `mysql8` 互相访问，不需要 `localhost`。

### 4. 密码管理

修改 MySQL root 密码需要同步 4 个地方：

| 位置 | 文件 | 说明 |
|------|------|------|
| 运行中的 MySQL 容器 | `docker exec mysql8 mysql -e "ALTER USER..."` | 立即生效 |
| 本地配置 | `application.properties` | 本地 mvn 启动用 |
| Docker 部署配置 | `application-docker.properties` | Docker compose 用 |
| Compose 文件 | `docker-compose.yml` | 新容器创建时用 |

MySQL 8 中 `root@'%'` 和 `root@'localhost'` 是两个不同用户，需要分别改密码。

**生产注意**：生产环境密码不应该写在配置文件里，应该通过 K8s Secret 或 Nacos 加密存储。

### 5. Minio 对象存储 + 头像上传

**组件**：Minio 是一个兼容 AWS S3 协议的对象存储服务，本地用来模拟阿里云 OSS。

**Minio Java SDK 工作流程**：

```
浏览器选中图片 → POST /api/pets/{id}/avatar
  → PetService.uploadAvatar()
    → MinioService.upload(file)     ← 通过 MinioClient SDK PUT 到 Minio
    → 更新 pet.avatar = objectName
    → MinioService.getUrl(objName)   ← 生成预签名 URL（GET，1天有效）
  → 返回 url 给前端

浏览器 <img src="{url}"> 直接访问 Minio 拿图片
```

**预签名 URL 的地址问题**：SDK 生成的 URL 用的是配置的 `minio.endpoint`（如 `http://minio:9000/...`），这个地址必须 Pod 和浏览器双方都能访问，否则图片无法显示。解决方案：Minio 容器加入 kind 网络 + `kubectl port-forward svc/minio 9000:9000` + `/etc/hosts` 添加 `127.0.0.1 minio`。

### 6. Docker 凭证助手（broken symlink）

**现象**：`docker pull` 报错 `docker-credential-desktop: executable file not found`

**原因**：`/usr/local/bin/docker-credential-desktop` 是一个符号链接，指向的目标文件不存在。

```
符号链接（快捷方式）：
  /usr/local/bin/docker-credential-desktop
    → /Volumes/Docker/Docker.app/...（目标已不存在 ❌）

修复后：
  /usr/local/bin/docker-credential-desktop
    → /Applications/Docker.app/...（真实文件 ✅）
```

**修复**：
```bash
sudo rm /usr/local/bin/docker-credential-desktop
sudo ln -s /Applications/Docker.app/Contents/Resources/bin/docker-credential-desktop \
            /usr/local/bin/docker-credential-desktop
```

**注意**：修复符号链接不需要停 Docker，只是文件系统操作。

### 6. Docker Compose 现状

`docker-compose`（有横杠）已停止更新，现在用 `docker compose`（没横杠，Docker CLI 内置命令）。`docker-compose.yml` 文件本身不用改。

**docker-compose.yml 中的关键依赖**：compose 中添加 `depends_on` 确保启动顺序（如先 MySQL 再应用），但不保证服务已就绪，仅保证容器启动顺序。

## kind 多节点集群

### 为什么用 kind

kind（Kubernetes in Docker）是 K8s 官方项目，用 Docker 容器模拟 K8s 节点。与 Docker Desktop 内置 K8s 不冲突，可以同时存在。

### 集群结构

```
kind create cluster --name demo-cluster

┌──────────────────────────────────┐
│ kind Docker 网络（172.20.0.0/16） │
│                                  │
│  control-plane  172.20.0.2       │ ← API Server / etcd / Scheduler
│  worker         172.20.0.?       │ ← 跑应用 Pod
│  worker2        172.20.0.?       │ ← 空载
│                                  │
│  ── 外部容器（也接入了 kind 网络）──  │
│  mysql8         172.20.0.5       │
│  redis          172.20.0.6       │
│  nacos          172.20.0.7       │
│  minio          172.20.0.8       │
└──────────────────────────────────┘
```

**多节点 vs 单节点**：
- 生产通常是 3 master + N worker，Pod 分布在多个 worker 上
- 节点宕机时 K8s 会自动把 Pod 调度到其他健康节点
- 本地学习和单机部署，单节点完全够用
- kind 支持多节点，方便学习调度、亲和性等概念

### kind 常用命令

```bash
kind get clusters                    # 列出集群
kind create cluster --name xxx       # 创建
kind delete cluster --name xxx       # 删除
kind load docker-image <镜像> --name <集群名>  # 导入镜像
```

### K8s 常用排查命令

```bash
# Pod 层
kubectl get pods -o wide                    # 看 Pod 状态/分布
kubectl describe pod <pod名>                 # 看事件（启动失败原因）
kubectl logs <pod名>                         # 当前日志
kubectl logs <pod名> --previous              # 上次崩溃日志
kubectl logs <pod名> --tail=100 -f           # 实时跟踪
kubectl exec -it <pod名> -- sh               # 进容器

# 节点层
kubectl get nodes -o wide                   # 节点状态
kubectl describe node <节点名>               # 节点详情
kubectl top nodes                           # 资源使用（需 metrics-server）

# 系统组件
kubectl get pods -n kube-system             # 核心组件状态

# 网络
kubectl get svc,endpoints                   # Service 和 Endpoint

# 扩缩容
kubectl scale deployment <名称> --replicas=3 # 扩容
```

**排查套路**：
```
出问题 → kubectl get pods（看状态）
       → kubectl describe pod（看事件）
       → kubectl logs（看日志）
       → 还没查到进容器：kubectl exec -it <pod> -- sh
```

## hostNetwork 说明

**正常 K8s 网络**：每个 Pod 有独立的集群内部 IP，kube-proxy 通过 Service ClusterIP 做负载均衡，多个 Pod 可以跑在同一节点上互不冲突。

**hostNetwork**：Pod 直接使用宿主机网络，不走 K8s 网络层。好处是网络简单（直接用节点 IP），坏处是端口冲突（一个节点只能跑一个同端口 Pod），生产不用。

本地用 `hostNetwork` 是为了解决 kind Pod 跨 Docker 网络访问外部容器的网络连接问题。

## Docker Compose vs K8s

| 场景 | 工具 | 配置文件 |
|------|------|---------|
| 本地快速调试 | `mvn spring-boot:run` | `application.properties` |
| 本地容器化 | `docker compose up` | `docker-compose.yml` |
| 本地 K8s 学习 | `kind` + `kubectl` | `k8s/deployment.yaml`、`k8s/service.yaml` |
| 生产 | ACK（阿里云） | K8s YAML + Nacos 配置 |

## 资源占用

当前本地环境内存占用（共约 3.6GB）：

| 容器 | 内存 | 说明 |
|------|------|------|
| Nacos | ~1.2 GB | Java 进程，内存大户 |
| control-plane | ~960 MB | K8s master，也是 Java |
| worker | ~840 MB | 跑 demo1 Pod |
| MySQL | ~430 MB | 数据库 |
| worker2 | ~246 MB | 空载 |
| Redis | ~9 MB | 内存友好 |

不使用时释放：
```bash
kind delete cluster --name demo-cluster    # 释放 ~2GB
docker stop mysql8 redis nacos minio       # 释放 ~1.6GB
```

## 暂停 vs 删除：如何选择

**日常暂停（周末）** → 停容器 + 删集群，数据不丢：

```bash
# 停掉一切
kind delete cluster --name demo-cluster
docker stop mysql8 redis nacos minio
```

**周末回来恢复** → 按下方流程重建

**确定不玩了** → 同上，另外删除 Docker 容器释放硬盘：
```bash
docker rm mysql8 redis nacos minio
```

## 周末后重建集群完整流程

### 第 1 步：启动依赖容器

```bash
docker start mysql8 redis nacos minio
```

### 第 2 步：创建 kind 集群并接入网络

```bash
# 创建集群
cat <<EOF | kind create cluster --name demo-cluster --config=-
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
- role: control-plane
- role: worker
- role: worker
EOF

# 把外部容器接入 kind 网络
docker network connect kind mysql8
docker network connect kind redis
docker network connect kind nacos
docker network connect kind minio
```

### 第 3 步：查询容器 IP 并更新配置

```bash
# 查 IP
docker inspect mysql8 redis nacos minio --format '{{.Name}}: {{(index .NetworkSettings.Networks "kind").IPAddress}}'

# 更新 k8s/external-services.yaml 中对应 Endpoints IP
```

### 第 4 步：构建镜像 + 部署

```bash
mvn clean package -DskipTests
docker build -t zoo:0.0.1 .
kind load docker-image zoo:0.0.1 --name demo-cluster
kubectl apply -f k8s/
kubectl get pods -w   # 等待 Ready
```

### 第 5 步：端口转发 + 访问

```bash
# /etc/hosts 加一行（仅首次，之后不用）
# 127.0.0.1 minio

kubectl port-forward svc/zoo 8080:8080 &
kubectl port-forward svc/minio 9000:9000 &
open http://localhost:8080/login.html
```

### 小结

```
日常暂停 → kind delete cluster + docker stop（数据全保留）
周末恢复 → docker start（30s） + kind create cluster（1min） + apply k8s/
彻底删除 → 同上 + docker rm（容器和数据销毁）
```

## 项目文件清单

```
zoo/
├── pom.xml                          # 依赖：Spring Boot 3.3.7 + MyBatis + Minio
├── Dockerfile                       # 镜像构建（Temurin 17 JRE）
├── docker-compose.yml               # Docker Compose 编排（mysql8 + redis + zoo）
├── src/main/resources/
│   ├── application.properties       # 本地 IDE 启动用
│   ├── application-k8s.properties   # K8s 部署用（mysql/minio/redis 配置）
│   ├── application-docker.properties
│   └── static/                      # login.html + home.html
├── k8s/
│   ├── deployment.yaml              # K8s Deployment（hostNetwork）
│   ├── service.yaml                 # K8s NodePort Service
│   └── external-services.yaml       # 外部服务映射（mysql/redis/nacos/minio）
├── sql/
│   └── init.sql
└── docs/
    └── local-dev-summary.md         # 本文档
```

## 常用操作速查

```bash
# === 启动环境 ===
docker start mysql8 redis nacos minio        # 启动依赖
kubectl get pods                              # 确认 Pod 运行

# === 访问应用 ===
kubectl port-forward svc/zoo 8080:8080 &
kubectl port-forward svc/minio 9000:9000 &   # 图片显示需要
# 浏览器 → http://localhost:8080/login.html
# 登录 → admin / 123456

# === 修改代码后重新部署 ===
mvn clean package -DskipTests
docker build -t zoo:0.0.1 .
kind load docker-image zoo:0.0.1 --name demo-cluster
kubectl delete pod -l app=zoo                   # Pod 自动重建

# === 查看日志 ===
kubectl logs -l app=zoo -f

# === 停环境 ===
kind delete cluster --name demo-cluster
docker stop mysql8 redis nacos minio
```
