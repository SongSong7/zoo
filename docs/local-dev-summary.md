# 本地开发环境搭建总结

## 整体架构

```
Mac 宿主机（12GB 内存）
│
├── Docker Desktop（~3.6GB 内存）
│   ├── mysql8:3306        ← 模拟阿里云 RDS
│   ├── redis:6379         ← 模拟阿里云 Redis 实例
│   ├── nacos:8848         ← 模拟生产 Nacos 配置中心
│   │
│   └── kind 集群（K8s）
│       ├── control-plane   ← master 节点（Scheduler/etcd/API Server）
│       ├── worker          ← 跑 demo1 Pod
│       └── worker2         ← 空载
│
└── IntelliJ IDEA + kubectl ← 开发 & 操作
```

## 生产 vs 本地对照

| 组件 | 生产（阿里云） | 本地模拟 |
|------|---------------|---------|
| 应用运行 | ACK Pod | kind Pod（hostNetwork） |
| 数据库 | 阿里云 RDS（VPC IP） | Docker mysql8 容器 |
| 缓存 | 阿里云 Redis 实例 | Docker redis 容器 |
| 配置中心 | Nacos 集群 | Docker nacos 容器（standalone） |
| 配置来源 | Nacos | Nacos（demo1.properties） |

应用代码里始终使用 K8s Service 名（`mysql`、`redis`、`nacos`），通过 Endpoints 指向实际 IP，本地和生产切换只需改 Endpoints 目标地址：

```yaml
# 本地
Endpoints:
  mysql  → 172.20.0.5
  redis  → 172.20.0.6
  nacos  → 172.20.0.7

# 生产
Endpoints:
  mysql  → 10.x.x.x（RDS VPC IP）
  redis  → 10.x.x.y（Redis VPC IP）
  nacos  → 内网 Nacos IP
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

**Nacos 中的配置**（demo1.properties / DEFAULT_GROUP）：

```properties
spring.datasource.url=jdbc:mysql://mysql:3306/demo1?serverTimezone=Asia/Shanghai
spring.datasource.username=root
spring.datasource.password=@Song5257
spring.data.redis.host=redis
spring.data.redis.port=6379
```

**关键文件**：

`bootstrap.properties`（连接 Nacos）：
```properties
spring.application.name=demo1
spring.cloud.nacos.config.server-addr=localhost:8848
spring.cloud.nacos.config.file-extension=properties
```

`application.properties`（本地）：
```properties
spring.application.name=demo1
spring.main.allow-bean-definition-overriding=true
spring.config.import=nacos:demo1.properties
spring.cloud.nacos.config.server-addr=localhost:8848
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

### 5. Docker 凭证助手（broken symlink）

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
│  control-plane  172.20.0.4       │ ← master 节点
│  ├── API Server                  │    接收 kubectl 命令
│  ├── etcd                        │    存储集群状态
│  ├── Scheduler                   │    决定 Pod 调度
│  └── Controller Manager          │    维持期望状态
│                                  │
│  worker         172.20.0.2       │ ← 跑应用 Pod
│  ├── kubelet                     │    接收调度指令
│  ├── kube-proxy                  │    网络规则
│  └── demo1 Pod                   │    你的应用
│                                  │
│  worker2        172.20.0.3       │ ← 空载
│  ├── kubelet                     │
│  └── kube-proxy                  │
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
kind delete cluster --name demo-cluster    # 释放 2GB
docker stop nacos mysql8 redis             # 释放 1.6GB
```

## 休眠 vs 删除：如何选择

**平时不玩了** → 只停容器，不要删：

```bash
# 停容器（数据毫发无损）
docker stop nacos mysql8 redis
docker stop demo-cluster-control-plane demo-cluster-worker demo-cluster-worker2

# 重启（一键恢复，所有数据/配置/网络不变）
docker start mysql8 redis nacos
docker start demo-cluster-control-plane demo-cluster-worker demo-cluster-worker2
kubectl port-forward deployment/demo1 9090:8080 &
curl http://localhost:9090/hello
```

**确定不玩了** → 删集群释放硬盘空间：

```bash
kind delete cluster --name demo-cluster
docker stop nacos mysql8 redis
```

## 重建集群完整流程

如果执行了 `kind delete cluster` 或者集群挂了，按以下步骤重建：

### 第 1 步：重建 kind 集群

```bash
kind create cluster --name demo-cluster --config=-
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
- role: control-plane
- role: worker
- role: worker
EOF
```

### 第 2 步：把依赖服务接入 kind 网络

```bash
docker network connect kind mysql8
docker network connect kind redis
docker network connect kind nacos
```

### 第 3 步：查新的网络 IP

重建后 Docker 容器的 IP 可能变了：

```bash
docker inspect mysql8 --format '{{.NetworkSettings.Networks.kind.IPAddress}}'
docker inspect redis --format '{{.NetworkSettings.Networks.kind.IPAddress}}'
docker inspect nacos --format '{{.NetworkSettings.Networks.kind.IPAddress}}'
```

### 第 4 步：更新 Nacos 配置（IP 变了才需要）

```bash
curl -X POST "http://localhost:8848/nacos/v1/cs/configs" \
  -d "dataId=demo1.properties" \
  -d "group=DEFAULT_GROUP" \
  -d "content=spring.datasource.url=jdbc:mysql://<新IP>:3306/demo1?serverTimezone=Asia/Shanghai
spring.datasource.username=root
spring.datasource.password=@Song5257
spring.data.redis.host=<新IP>
spring.data.redis.port=6379" \
  -d "type=properties"
```

### 第 5 步：更新 external-services.yaml 的 Endpoints IP

改 `k8s/external-services.yaml` 中 `mysql`、`redis`、`nacos` 的 Endpoints IP。

### 第 6 步：重新打包 + 构建镜像 + 部署

```bash
mvn clean package -DskipTests
docker build -t demo1:0.0.1 .
kind load docker-image demo1:0.0.1 --name demo-cluster
kubectl apply -f k8s/
kubectl get pods -w   # 等待 Ready
```

### 小结

```
日常暂停 → docker stop（容器/数据/CID 全保留）
彻底删除 → kind delete cluster（集群销毁，需重建）
重启恢复 → docker start（30 秒恢复一切）
```

## 项目文件清单

```
demo1/
├── pom.xml                          # 依赖：Spring Boot 3.3.7 + Nacos + MyBatis
├── Dockerfile                       # 镜像构建（Temurin 17 JRE）
├── docker-compose.yml               # Docker Compose 编排（mysql8 + redis + demo1）
├── src/main/resources/
│   ├── bootstrap.properties         # 已废弃（改用 spring.config.import）
│   ├── application.properties       # 本地配置 + Nacos 引用
│   └── application-docker.properties # Docker Compose 配置
├── k8s/
│   ├── deployment.yaml              # K8s Deployment（hostNetwork + Nacos 连接）
│   ├── service.yaml                 # K8s NodePort Service
│   └── external-services.yaml       # 外部服务映射（Service + Endpoints）
└── docs/
    └── local-dev-summary.md         # 本文档
```

## 常用操作速查

```bash
# 启动本地 K8s 环境
docker start mysql8 redis nacos               # 启动依赖服务
kubectl config use-context kind-demo-cluster   # 切到 kind 集群
kubectl get pods                               # 确认 Pod 运行

# 修改 Nacos 配置
# 浏览器打开 http://localhost:8848/nacos
# 编辑 demo1.properties → 发布 → 应用自动刷新

# 访问应用
kubectl port-forward deployment/demo1 9090:8080 &
curl http://localhost:9090/hello

# 重新部署（修改代码后）
mvn clean package -DskipTests
docker build -t demo1:0.0.1 .
kind load docker-image demo1:0.0.1 --name demo-cluster
kubectl rollout restart deployment/demo1

# 查看日志
kubectl logs -l app=demo1 -f
```
