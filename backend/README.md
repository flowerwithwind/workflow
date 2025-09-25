# ShowWorkflow 后端服务

基于SpringBoot2的文件上传和PDF转换后端服务。

## 功能特性

- ✅ 接收前端上传的HTML文件（支持2个文件）
- ✅ 将HTML文件转换为PDF格式
- ✅ 按时间戳创建文件夹结构存储文件
- ✅ 支持保存最多3次历史版本
- ✅ 提供历史文件列表查询接口
- ✅ 提供单个历史文件内容查询接口
- ✅ 完整的错误处理和路径管理

## API接口

### 文件上传
```
POST /api/files/upload
Content-Type: multipart/form-data

参数：
- files: 2个HTML文件
- sessionId: 会话ID（用于区分不同用户或会话）
```

### 获取历史文件列表
```
GET /api/files/history/{sessionId}
```

### 获取单个历史文件详情
```
GET /api/files/history/{sessionId}/{fileId}
```

### 下载原始文件
```
GET /api/files/download/{sessionId}/{fileId}
```

### 下载PDF文件
```
GET /api/files/download-pdf/{sessionId}/{fileId}
```

## 启动方式

```bash
# 编译项目
mvn clean package

# 运行项目
java -jar target/showworkflow-backend-1.0.0.jar

# 或者使用Maven运行
mvn spring-boot:run
```

## 项目结构

```
src/main/java/com/showworkflow/
├── Application.java              # 主启动类
├── config/
│   └── FileStorageConfig.java    # 文件存储配置
├── controller/
│   └── FileController.java       # 文件操作控制器
├── entity/
│   └── FileHistory.java          # 文件历史记录实体
├── exception/
│   └── GlobalExceptionHandler.java # 全局异常处理
└── service/
    ├── FileStorageService.java   # 文件存储服务
    └── PdfConversionService.java # PDF转换服务
```

## 技术栈

- Spring Boot 2.7.18
- Apache PDFBox 2.0.29
- Java 11