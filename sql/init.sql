-- ============================================
-- Dog Demo 数据库初始化脚本
-- 用法: mysql -u root -p < init.sql
-- ============================================

CREATE DATABASE IF NOT EXISTS demo1 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE demo1;

-- 欢迎语
DROP TABLE IF EXISTS greeting;
CREATE TABLE greeting (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    message VARCHAR(255)
);
INSERT INTO greeting VALUES (1, 'Hello from Spring Boot — 老狗稳如狗！');

-- 用户表
DROP TABLE IF EXISTS users;
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(100) NOT NULL,
    nickname VARCHAR(50)
);
INSERT INTO users VALUES (1, 'admin', '123456', '管理员');

-- 宠物表（网红狗猫）
DROP TABLE IF EXISTS pet;
CREATE TABLE pet (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL COMMENT '名字',
    breed VARCHAR(50) COMMENT '品种',
    type VARCHAR(10) NOT NULL COMMENT 'dog/cat',
    followers VARCHAR(20) COMMENT '粉丝数',
    description VARCHAR(200) COMMENT '简介',
    avatar VARCHAR(500) COMMENT '头像MinIO对象名',
    platform VARCHAR(20) DEFAULT '抖音' COMMENT '抖音/小红书'
) DEFAULT CHARSET=utf8mb4;

-- 抖音网红狗
INSERT INTO pet (name, breed, type, followers, description, platform) VALUES
('王可可', '金毛', 'dog', '1680万', '国民级网红狗，每天吃好喝好，坐拥千万粉丝', '抖音'),
('马达与发财', '柯基', 'dog', '950万', '柯基界顶流CP，屁股扭扭扭，治愈一整天', '抖音'),
('哈尼', '柴犬', 'dog', '820万', '表情包大户，治愈系笑容，柴犬界顶流', '抖音'),
('二哈拆家队', '哈士奇', 'dog', '720万', '拆家小能手，每天一个拆家小技巧', '抖音'),
('极品小法斗', '法国斗牛犬', 'dog', '650万', '呆萌小短腿，浑身都是戏，法斗一哥', '抖音'),
('金毛暖男团', '金毛', 'dog', '580万', '暖男金毛天团，每个视频都让人暖心', '抖音'),
('拉布拉猪', '拉布拉多', 'dog', '520万', '谁说拉布拉多聪明？这是一只吃饭第一名', '抖音'),
('萨摩耶不耶', '萨摩耶', 'dog', '480万', '微笑天使，每天一个不耶小表情', '抖音'),
('边境牧羊侠', '边境牧羊犬', 'dog', '420万', '智商碾压主人，狗界爱因斯坦', '抖音'),
('网红泰迪团', '泰迪', 'dog', '380万', '小短腿大能量，泰日天本天', '抖音');

-- 抖音网红猫
INSERT INTO pet (name, breed, type, followers, description, platform) VALUES
('尿尿是只猫', '英短蓝猫', 'cat', '2100万', '台词之王，每句话都是金句，猫界脱口秀一哥', '抖音'),
('刘二豆', '橘猫', 'cat', '1500万', '会说话的傲娇大小姐，大橘为重', '抖音'),
('矮脚小奶猫', '曼基康猫', 'cat', '860万', '腿短到离谱，萌到犯规，每天只想吸一口', '抖音'),
('铁锹与女友', '布偶猫', 'cat', '680万', '颜值天花板，仙女猫本猫，布偶界顶流', '抖音'),
('吾皇万睡', '大橘', 'cat', '550万', '每天都在想怎么篡位，人送外号吾皇', '抖音'),
('狸花猫的日常', '中华狸花猫', 'cat', '480万', '国货之光，抓老鼠小能手，农村一霸', '抖音'),
('无毛猫斯芬克斯', '斯芬克斯猫', 'cat', '420万', '外星生物降临，无毛也挡不住魅力', '抖音'),
('缅因大可爱', '缅因猫', 'cat', '390万', '巨猫来袭，体型惊人但性格温柔', '抖音'),
('美短小虎斑', '美国短毛猫', 'cat', '350万', '虎斑纹大眼萌，每天要亲亲抱抱举高高', '抖音'),
('折耳萌主', '苏格兰折耳猫', 'cat', '320万', '折耳小天使，乖巧坐等投喂', '抖音');

-- 小红书热门
INSERT INTO pet (name, breed, type, followers, description, platform) VALUES
('奶油法斗崽', '法国斗牛犬', 'dog', '120万', '小红书法斗担当，奶油色小可爱', '小红书'),
('柴犬研究所', '柴犬', 'dog', '98万', '每日分享柴犬日常，豆柴爱好者的天堂', '小红书'),
('棉花糖比熊', '比熊', 'dog', '85万', '比熊美容日记，每一帧都是棉花糖', '小红书'),
('飞耳约克夏', '约克夏', 'dog', '72万', '飞耳造型达人，宠物时尚博主', '小红书'),
('喵星人李百万', '英短金渐层', 'cat', '150万', '小红书猫界顶流，金渐层颜值暴击', '小红书'),
('布偶猫小仙女', '布偶猫', 'cat', '88万', '每日穿搭 + 布偶猫，神仙颜值组合', '小红书'),
('橘座请上朝', '橘猫', 'cat', '66万', '橘座每天上朝理政，铲屎官跪安吧', '小红书');

-- 宠物生活照
DROP TABLE IF EXISTS pet_photo;
CREATE TABLE pet_photo (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id BIGINT NOT NULL,
    object_name VARCHAR(500) NOT NULL COMMENT 'MinIO对象名',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
