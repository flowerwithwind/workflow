package com.showworkflow.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showworkflow.entity.FileHistory;
import com.showworkflow.service.DifyService;
import com.showworkflow.service.FileStorageService;
import com.showworkflow.service.WordConversionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/files")
@CrossOrigin(origins = "http://localhost:5173")
public class FileController {

    private final FileStorageService fileStorageService;
    private final WordConversionService wordConversionService;
    private final DifyService difyService;

    @Autowired
    public FileController(FileStorageService fileStorageService,
                         WordConversionService wordConversionService,
                         DifyService difyService) {
        this.fileStorageService = fileStorageService;
        this.wordConversionService = wordConversionService;
        this.difyService = difyService;
    }

    // @PostMapping(value = "/process-word", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    // public ResponseEntity<?> processWordFiles(
    //         @RequestParam("files") MultipartFile[] files,
    //         @RequestParam("sessionId") String sessionId) {
        
    //     try {
    //         if (files.length != 2) {
    //             return ResponseEntity.badRequest().body("请上传2个Word文档");
    //         }

    //         for (MultipartFile file : files) {
    //             if (!file.getOriginalFilename().endsWith(".docx")) {
    //                 return ResponseEntity.badRequest().body("只支持Word文档格式(.docx)");
    //             }
    //         }

    //         // 直接调用dify服务处理文件
    //         String result1 = difyService.uploadAndGetJson(files[0]);
    //         String result2 = difyService.uploadAndGetJson(files[1]);
            
    //         // 返回dify服务的处理结果
    //         return ResponseEntity.ok(Map.of(
    //             "result1", result1,
    //             "result2", result2
    //         ));

    //     } catch (IOException e) {
    //         return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
    //                 .body("文件处理失败: " + e.getMessage());
    //     }
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadFiles(
            @RequestParam("files") MultipartFile[] files,
            @RequestParam("sessionId") String sessionId) {
        
        if (files == null || files.length != 2) {
            return ResponseEntity.badRequest().body("请上传监督检查记录和整改通知书两个文件");
        }
        
        log.info("文件上传请求 - sessionId: {}, 文件1: {}, 文件2: {}", 
            sessionId, files[0].getOriginalFilename(), files[1].getOriginalFilename());
        
        try {
            // 验证文件格式
            for (MultipartFile file : files) {
                String filename = file.getOriginalFilename();
                if (filename == null || (!filename.endsWith(".docx") && !filename.endsWith(".doc"))) {
                    return ResponseEntity.badRequest().body("只支持Word文档格式(.doc/.docx)");
                }
            }

            // 1. 发送到Dify处理
            String difyResponse = difyService.processFilesToDify(files[0], files[1]);
            log.info("Dify处理结果: {}", difyResponse);

            // 2. 提取实际的JSON数据
            String actualJsonData = extractJsonDataFromDifyResponse(difyResponse);
            log.info("提取的JSON数据: {}", actualJsonData);

            // 3. 存储原始文件
            Map<String, Object> storageResult = fileStorageService.storeFiles(files, sessionId);

            // 4. 填充Word模板
            String templateName = "行政处罚立案审批表模版.docx";
            log.info("开始填充Word模板，模板名称: {}", templateName);
            String outputPath;
            try {
                outputPath = wordConversionService.fillCaseForm(actualJsonData, templateName);
                log.info("Word模板填充成功，输出路径: {}", outputPath);
            } catch (Exception e) {
                log.error("Word模板填充失败: {}", e.getMessage(), e);
                throw new IOException("Word模板填充失败: " + e.getMessage(), e);
            }
            
            // 返回结果
            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("originalFiles", storageResult.get("originalFiles"));
            result.put("outputPath", outputPath);
            result.put("jsonData", actualJsonData);
            
            return ResponseEntity.ok(result);

        } catch (IOException e) {
            log.error("文件处理失败 - sessionId: {}, 错误: {}", sessionId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("文件处理失败: " + e.getMessage());
        }
    }

    @GetMapping("/history/{sessionId}")
    public ResponseEntity<List<FileHistory>> getFileHistories(@PathVariable String sessionId) {
        List<FileHistory> histories = fileStorageService.getFileHistories(sessionId);
        return ResponseEntity.ok(histories);
    }

    @GetMapping("/history/{sessionId}/{fileId}")
    public ResponseEntity<?> getFileHistory(@PathVariable String sessionId, @PathVariable String fileId) {
        FileHistory history = fileStorageService.getFileHistory(sessionId, fileId);
        if (history == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(history);
    }

    @GetMapping("/download/{sessionId}/{fileId}")
    public ResponseEntity<byte[]> downloadFile(@PathVariable String sessionId, @PathVariable String fileId) {
        log.info("文件下载请求 - sessionId: {}, fileId: {}", sessionId, fileId);
        try {
            FileHistory history = fileStorageService.getFileHistory(sessionId, fileId);
            if (history == null) {
                return ResponseEntity.notFound().build();
            }

            byte[] content = fileStorageService.getFileContent(history.getStoredFilePath());
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.setContentDispositionFormData("attachment", history.getOriginalFileName());

            log.info("文件下载成功 - sessionId: {}, fileId: {}, 文件名: {}", 
                sessionId, fileId, history.getOriginalFileName());
            return new ResponseEntity<>(content, headers, HttpStatus.OK);

        } catch (IOException e) {
            log.error("文件下载失败 - sessionId: {}, fileId: {}, 错误: {}", 
                sessionId, fileId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/fill-case-form")
    public ResponseEntity<String> fillCaseForm(
            @RequestParam("jsonData") String jsonData,
            @RequestParam("templateName") String templateName) {
        
        try {
            String templatePath = "templates/" + templateName;
            String outputPath = "generated/" + templateName.replace("（模板）", "") + "_" + System.currentTimeMillis() + ".docx";
            
            wordConversionService.fillCaseApprovalForm(jsonData, templatePath, outputPath);
            
            return ResponseEntity.ok("立案审批表生成成功: " + outputPath);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("立案审批表生成失败: " + e.getMessage());
        }
    }


    @GetMapping("/download-word/{sessionId}/{fileId}")
    public ResponseEntity<byte[]> downloadWord(@PathVariable String sessionId, @PathVariable String fileId) {
        try {
            FileHistory history = fileStorageService.getFileHistory(sessionId, fileId);
            if (history == null) {
                return ResponseEntity.notFound().build();
            }

            byte[] content = fileStorageService.getFileContent(history.getWordFilePath());
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.setContentDispositionFormData("attachment", history.getOriginalFileName());

            return new ResponseEntity<>(content, headers, HttpStatus.OK);

        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * 从Dify响应中提取实际的JSON数据
     */
    private String extractJsonDataFromDifyResponse(String difyResponse) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode rootNode = mapper.readTree(difyResponse);

            // 从 data.outputs.text 中提取JSON字符串
            JsonNode dataNode = rootNode.get("data");
            if (dataNode != null) {
                JsonNode outputsNode = dataNode.get("outputs");
                if (outputsNode != null) {
                    JsonNode textNode = outputsNode.get("text");
                    if (textNode != null) {
                        return textNode.asText();
                    }
                }
            }

            // 如果没有找到嵌套结构，返回原始数据
            log.warn("无法从Dify响应中提取JSON数据，使用原始响应");
            return difyResponse;

        } catch (Exception e) {
            log.error("提取JSON数据失败: {}", e.getMessage(), e);
            return difyResponse;
        }
    }
}