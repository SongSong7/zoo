terraform {
  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "~> 3.0"
    }
  }
}

provider "docker" {}

# 引用已存在的网络（不创建）
data "docker_network" "demo-net" {
  name = "demo-net"
}

# 注意：不再声明 docker_image.mysql 资源
resource "docker_container" "mysql8" {
  image = "mysql:8.0"  # 直接使用镜像名，Terraform 不会管理该镜像生命周期
  name  = "mysql8"
  env   = ["MYSQL_ROOT_PASSWORD=123456", "MYSQL_DATABASE=demo1"]
  ports {
    internal = 3306
    external = 3306
  }
  volumes {
    container_path = "/var/lib/mysql"
    host_path      = "/Users/songxulong/docker/mysql8/data"
  }
  networks_advanced {
    name = data.docker_network.demo-net.name
  }
}

# 自定义镜像仍需构建，所以保留 docker_image.demo1（可选是否保留）
# 如果 demo1 镜像也需要保留（比如频繁重建容器但不想重复 build），也可考虑不声明 image 资源，
# 但那样就无法用 Terraform 触发 rebuild。权衡如下：

resource "docker_image" "demo1" {
  name = "demo1:latest"
  build {
    context = "/Users/songxulong/IdeaProjects/demo1"
  }

  # 可选：防止 destroy 时删除此镜像（如果你希望保留构建好的镜像）
  # lifecycle {
  #   prevent_destroy = true
  # }
}

resource "docker_container" "demo1" {
  image = docker_image.demo1.image_id  # 或者也可以直接写 "demo1:latest"，但会失去 build 触发能力
  name  = "demo1"
  ports {
    internal = 8080
    external = 8080
  }
  networks_advanced {
    name = data.docker_network.demo-net.name
  }
  depends_on = [docker_container.mysql8]
}