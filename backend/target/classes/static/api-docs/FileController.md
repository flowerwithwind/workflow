# FileController API 文档

## 基础信息
- 路径前缀: `/api/files`
- 跨域配置: 允许所有来源(`*`)
- 会话ID: 
  - 可由前端生成UUID (推荐)
  ```javascript
  const sessionId = crypto.randomUUID();
  ```
  - 或通过专用接口获取
  - 需在整个会话期间保持一致

## 接口列表

### 1. 处理Word文档
`POST /process-word`

**请求参数:**
- `files`: 必须上传2个.docx格式的Word文档(MultipartFile[])
- `sessionId`: 会话ID(String)

**响应:**
- 成功: 200 OK, 返回包含两个处理结果的JSON
```json
{
  "result1": "Dify处理结果1",
  "result2": "Dify处理结果2"
}
```
- 失败:
  - 400: 文件数量不为2或格式不正确
  - 500: 文件处理异常

---

### 2. 文件上传
`POST /upload`

**请求参数:**
- `files`: 必须上传2个.docx文件(MultipartFile[])
- `sessionId`: 会话ID(String)

**响应:**
- 成功: 200 OK, 返回存储结果
- 失败:
  - 400: 文件数量不为2或格式不正确
  - 500: 文件存储异常

---

### 3. 获取文件历史列表
`GET /history/{sessionId}`

**路径参数:**
- `sessionId`: 会话ID

**响应:**
- 200 OK: 返回FileHistory对象列表

---

### 4. 获取单个文件历史
`GET /history/{sessionId}/{fileId}`

**路径参数:**
- `sessionId`: 会话ID
- `fileId`: 文件ID

**响应:**
- 200 OK: 返回FileHistory对象
- 404: 未找到记录

---

### 5. 下载文件
`GET /download/{sessionId}/{fileId}`

**路径参数:**
- `sessionId`: 会话ID
- `fileId`: 文件ID

**响应:**
- 200 OK: 返回文件字节流(application/octet-stream)
- 404: 未找到文件
- 500: 文件读取异常

---

### 6. 填充案件表单
`POST /fill-case-form`

**请求参数:**
- `jsonData`: JSON格式的案件数据
- `templateName`: 模板文件名

**响应:**
- 200 OK: 返回生成文件路径
- 500: 模板处理异常

---

### 7. 下载Word文件
`GET /download-word/{sessionId}/{fileId}`

**路径参数:**
- `sessionId`: 会话ID
- `fileId`: 文件ID

**响应:**
- 200 OK: 返回Word文件字节流
- 404: 未找到文件
- 500: 文件读取异常