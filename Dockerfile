# 使用官方 OpenJDK 17 运行时镜像
#FROM openjdk:17-jdk-slim
# 官方 Temurin 17 JRE 镜像，DaoCloud 有缓存
FROM docker.m.daocloud.io/eclipse-temurin:17-jre

# 把 jar 拷进去
COPY target/zoo-0.0.1-SNAPSHOT.jar app.jar

# 暴露端口
EXPOSE 8080

# 启动命令
ENTRYPOINT ["java","-jar","/app.jar"]