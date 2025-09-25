<script setup>
import { ref, onMounted, nextTick } from 'vue'
import { renderAsync } from 'docx-preview'
import { uploadFiles, downloadFile as apiDownloadFile } from '../api/fileService.js'

// 上传状态
const uploadStatus = ref({
  supervision_record: {
    file: null,
    progress: 0,
    status: 'waiting' // waiting, uploading, success, error
  },
  correction_order: {
    file: null,
    progress: 0,
    status: 'waiting'
  }
})

// 处理文件上传
async function handleFileUpload(itemId, files) {
  if (!files || files.length === 0) return
  
  const file = files[0]
  uploadStatus.value[itemId] = {
    file,
    progress: 0,
    status: 'uploading'
  }
  
  try {
    // 调用真实的上传API
    const result = await uploadFiles([file], (progress) => {
      // 更新上传进度
      uploadStatus.value[itemId].progress = progress
    })
    
    // 上传成功
    uploadStatus.value[itemId].status = 'success'
    
    // 更新文件路径 - 在实际应用中，这里应该使用后端返回的文件路径
    const stageItem = stages.value[0].items.find(i => i.id === itemId)
    if (stageItem) {
      // 为了演示，我们仍然使用本地URL，但在实际应用中应该使用后端返回的路径
      stageItem.filePath = URL.createObjectURL(file)
      // 如果后端返回了fileId，可以保存它用于后续操作
      if (result.fileId) {
        stageItem.fileId = result.fileId
      }
    }
    
    console.log('文件上传成功:', result)
    
    // 检查是否可以生成材料
    checkGenerateMaterialsStatus()
  } catch (error) {
    // 上传失败
    uploadStatus.value[itemId].status = 'error'
    console.error('文件上传失败:', error)
    // 检查是否可以生成材料
    checkGenerateMaterialsStatus()
    // 这里可以添加错误提示
  }
}

// 定义案件阶段数据
const stages = ref([
  { id: 1, name: '材料上传', expanded: true, items: [
    { id: 'materials_upload', name: '材料上传', type: 'docx', filePath: '' }
  ]},
  { id: 2, name: '立案审批', expanded: false, items: [
    { id: 'case_approval', name: '立案审批表', type: 'docx', filePath: '' }
  ]},
  { id: 3, name: '收集案件证据', expanded: false, items: [
    { id: 'interrogation_record', name: '询问笔录', type: 'docx', filePath: '' }
  ]},
  { id: 4, name: '处罚材料', expanded: false, items: [
    { id: 'administrative_penalty_approval', name: '呈请行政处罚审批表', type: 'pdf', filePath: '/呈请行政处罚审批表.pdf' },
    { id: 'administrative_penalty_notice', name: '行政处罚前告知笔录', type: 'pdf', filePath: '/行政处罚前告知笔录.pdf' },
    { id: 'administrative_penalty_decision', name: '行政处罚决定书', type: 'pdf', filePath: '/行政处罚决定书.pdf' }
  ]}
])

// 当前选择的阶段和项目
const selectedStage = ref('materials_upload')

// 当前预览的文档
const previewDocument = ref(null)
// 用于存放Word文档预览的容器引用
const docxContainer = ref(null)
// 记录当前加载的Word文档，用于清理旧的预览
let currentDocxPreview = null

// 检查文件是否存在
const fileExists = (filePath) => {
  if (!filePath) return false
  // 在实际应用中，可以通过API检查文件是否存在
  // 这里简单返回true，假设所有文件都存在
  return true
}

// 获取文件URL
const getFileUrl = (item) => {
  if (!item || !item.filePath) return ''
  return item.filePath
}

// 用于生成材料功能
const canGenerateMaterials = ref(false)

// 检查是否可以生成材料
function checkGenerateMaterialsStatus() {
  const supervisionRecord = uploadStatus.value.supervision_record
  const correctionOrder = uploadStatus.value.correction_order
  
  // 只有当两个文件都上传成功后，才可以生成材料
  canGenerateMaterials.value = 
    supervisionRecord.status === 'success' && 
    correctionOrder.status === 'success'
}

import { sendFilesToBackend } from '../api/fileService.js'

// 生成材料
async function generateMaterials() {
  if (!canGenerateMaterials.value) return
  
  try {
    console.log('开始发送文件到后端...')
    const result = await sendFilesToBackend()
    console.log('文件发送成功:', result)
    
    // 重置上传状态
    uploadStatus.value = {
      supervision_record: {
        file: null,
        progress: 0,
        status: 'waiting'
      },
      correction_order: {
        file: null,
        progress: 0,
        status: 'waiting'
      }
    }
    
    // 更新生成材料状态
    canGenerateMaterials.value = false
    
    // 更新立案审批表的文件路径
    if (result && result.filePath) {
      // 找到立案审批表项目并更新其文件路径
      const caseApprovalStage = stages.value.find(stage => stage.id === 2)
      if (caseApprovalStage) {
        const caseApprovalItem = caseApprovalStage.items.find(item => item.id === 'case_approval')
        if (caseApprovalItem) {
          caseApprovalItem.filePath = result.filePath
          // 展开立案审批阶段
          caseApprovalStage.expanded = true
          // 自动选择立案审批表进行预览
          nextTick(() => {
            selectStageItem(caseApprovalItem)
          })
        }
      }
    }
    
    alert('材料生成成功！立案审批表已生成，可以在左侧菜单查看。')
  } catch (error) {
    console.error('生成材料时出错:', error)
    alert(`生成材料失败: ${error.message}`)
  }
}

// 对话框消息
const chatMessages = ref([
  { sender: 'system', content: '欢迎回来，管理员' }
])
const chatInput = ref('')
const isChatExpanded = ref(false)
const chatHeight = ref(150)
const isDragging = ref(false)
const startY = ref(0)
const startHeight = ref(0)

// 切换阶段展开/收起
function toggleStage(stageId) {
  const stage = stages.value.find(s => s.id === stageId)
  if (stage) {
    stage.expanded = !stage.expanded
  }
}

// 选择阶段项目
function selectStageItem(item) {
  console.log('选择阶段项目:', item)
  selectedStage.value = item.id
  previewDocument.value = item
  
  // 根据文件类型自动渲染不同的文档
  if (item.type === 'docx') {
    nextTick(() => {
      renderWordDocument(item.filePath)
    })
  } else if (item.type === 'pdf') {
    // 对于PDF文件，调用预览函数
    previewPdf(item)
  }
}

// 选择案件
function selectCase(caseItem) {
  selectedCase.value = caseItem
}

// 发送消息
function sendMessage() {
  if (chatInput.value.trim()) {
    chatMessages.value.push({ sender: 'user', content: chatInput.value })
    chatInput.value = ''
    // 模拟系统回复
    setTimeout(() => {
      chatMessages.value.push({ sender: 'system', content: '收到您的消息，正在处理...' })
    }, 1000)
  }
}

// 下载文件
async function downloadFile(filePath) {
  if (!filePath) return
  
  // 如果文档有fileId，使用API下载；否则使用本地下载
  if (previewDocument.value && previewDocument.value.fileId) {
    try {
      // 从路径中提取文件名
      const fileName = filePath.split('/').pop() || '文档.pdf'
      await apiDownloadFile(previewDocument.value.fileId, fileName)
    } catch (error) {
      console.error('API下载失败，尝试本地下载:', error)
      // 降级到本地下载
      fallbackLocalDownload(filePath)
    }
  } else {
    // 本地下载
    fallbackLocalDownload(filePath)
  }
}

// 本地下载作为降级方案
function fallbackLocalDownload(filePath) {
  // 创建一个临时的a标签用于下载
  const link = document.createElement('a')
  link.href = filePath
  // 从路径中提取文件名
  const fileName = filePath.split('/').pop()
  link.download = fileName || '文档.pdf'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
}

// 渲染Word文档
async function renderWordDocument(filePath) {
  // 清除旧的预览内容
  if (docxContainer.value) {
    docxContainer.value.innerHTML = ''
  }
  
  // 检查文件路径是否有效
  if (!filePath || typeof filePath !== 'string') {
    console.error('无效的文件路径:', filePath);
    if (docxContainer.value) {
      docxContainer.value.innerHTML = '<p style="color: #ff4d4f;">无效的文件路径</p>';
    }
    return;
  }

  try {
    // 处理文件路径，转换为正确的API访问URL
    let fileUrl = filePath;
    if (filePath.includes('generated/')) {
      // 如果是生成的文件路径，转换为API访问URL
      const fileName = filePath.split('generated/').pop();
      fileUrl = `http://localhost:35005/api/generated/${fileName}`;
    } else if (filePath.startsWith('/')) {
      // 如果是相对路径，添加基础URL
      fileUrl = `${window.location.origin}${filePath}`;
    }
    
    console.log('尝试加载文件:', fileUrl);
    
    // 使用fetch API读取文件
    const response = await fetch(fileUrl);
    
    // 检查响应状态
    if (!response.ok) {
      throw new Error(`文件请求失败: ${response.status} ${response.statusText}`);
    }

    // 检查Content-Type
    const contentType = response.headers.get('Content-Type');
    console.log('文件Content-Type:', contentType);
    
    // 如果Content-Type不是Word文档，尝试直接下载文件
    if (!contentType || !contentType.includes('application/vnd.openxmlformats-officedocument.wordprocessingml.document')) {
      console.error('文件Content-Type不是Word文档:', contentType);
      
      if (docxContainer.value) {
        docxContainer.value.innerHTML = `
          <div style="text-align: center; padding: 20px;">
            <p style="color: #ff4d4f; margin-bottom: 15px;">无法预览文档，服务器返回了错误的文件类型: ${contentType || '未知'}</p>
            <p style="margin-bottom: 15px;">请尝试直接下载文件查看</p>
            <button 
              style="padding: 8px 16px; background-color: #1890ff; color: white; border: none; border-radius: 4px; cursor: pointer;"
              onclick="window.open('${fileUrl}', '_blank')">
              下载文件
            </button>
          </div>
        `;
      }
      return;
    }

    // 获取文件内容
    const arrayBuffer = await response.arrayBuffer();
    
    // 检查文件大小是否合理
    if (arrayBuffer.byteLength < 100) {
      throw new Error('文件大小过小，可能不是有效的Word文档');
    }

    if (docxContainer.value) {
      try {
        // 使用docx-preview库渲染文档
        await renderAsync(arrayBuffer, docxContainer.value, null, {
          className: "docx-rendered",
          inWrapper: true,
          ignoreLastRenderedPageBreak: true
        });
        
        // 保存当前预览的引用
        currentDocxPreview = docxContainer.value.firstChild;
      } catch (renderError) {
        console.error('渲染Word文档失败:', renderError);
        throw renderError; // 重新抛出错误以便在外层catch中处理
      }
    }
  } catch (error) {
    console.error('渲染Word文档失败:', error);
    if (docxContainer.value) {
      let errorMessage = '文档预览失败: ';
      
      if (error.message.includes('Content-Type')) {
        errorMessage += '服务器返回了错误的文件类型';
      } else if (error.message.includes('文件请求失败')) {
        errorMessage += error.message;
      } else if (error.message.includes('zip') || error.message.includes('JSZip') || error.message.includes('central directory')) {
        errorMessage += '文件内容不是有效的Word文档格式';
      } else {
        errorMessage += error.message || '未知错误';
      }
      
      docxContainer.value.innerHTML = `
        <div style="text-align: center; padding: 20px;">
          <p style="color: #ff4d4f; margin-bottom: 15px;">${errorMessage}</p>
          <p style="margin-bottom: 15px;">请尝试直接下载文件查看</p>
          <button 
            style="padding: 8px 16px; background-color: #1890ff; color: white; border: none; border-radius: 4px; cursor: pointer;"
            onclick="window.open('${filePath}', '_blank')">
            下载文件
          </button>
        </div>
      `;
    }
  }
}

// 预览PDF文件
function previewPdf(item) {
  if (!item || !item.filePath) {
    console.error('文件路径不存在')
    return
  }
  
  // 不再跳转到新窗口，而是在当前页面预览PDF
  previewDocument.value = {
    name: item.name,
    type: 'pdf',
    filePath: item.filePath
  }
}

// 全屏查看PDF
function viewFullScreenPdf(item) {
  if (!item || !item.filePath) {
    console.error('文件路径不存在')
    return
  }
  
  console.log('正在打开全屏PDF预览:', item.filePath)
  
  // 创建全屏预览层
  const overlay = document.createElement('div')
  overlay.className = 'pdf-fullscreen-overlay'
  
  // 创建PDF查看器 - 使用iframe而不是object，以确保更好的兼容性
  const viewer = document.createElement('iframe')
  viewer.src = item.filePath
  viewer.className = 'pdf-fullscreen-viewer'
  viewer.setAttribute('allowfullscreen', 'true')
  
  // 创建关闭按钮
  const closeBtn = document.createElement('button')
  closeBtn.className = 'pdf-fullscreen-close'
  closeBtn.innerHTML = '×'
  closeBtn.onclick = (e) => {
    e.stopPropagation() // 阻止事件冒泡
    document.body.removeChild(overlay)
    document.body.style.overflow = 'auto'
  }
  
  // 组装并添加到页面
  overlay.appendChild(viewer)
  overlay.appendChild(closeBtn)
  document.body.appendChild(overlay)
  document.body.style.overflow = 'hidden'
  
  // 确保iframe加载完成
  viewer.onload = () => {
    console.log('PDF预览已加载')
  }
  
  // 防止点击overlay时关闭
  overlay.onclick = (e) => {
    e.stopPropagation()
  }
}

// 切换聊天框展开/折叠
function toggleChat() {
  isChatExpanded.value = !isChatExpanded.value
}

// 开始拖动
function startDrag(e) {
  if (!isChatExpanded.value) return
  
  isDragging.value = true
  startY.value = e.clientY
  startHeight.value = chatHeight.value
  
  // 添加全局事件监听
  document.addEventListener('mousemove', onDrag)
  document.addEventListener('mouseup', stopDrag)
}

// 拖动中
function onDrag(e) {
  if (!isDragging.value) return
  
  const deltaY = startY.value - e.clientY
  const newHeight = Math.max(50, Math.min(500, startHeight.value + deltaY))
  chatHeight.value = newHeight
}

// 停止拖动
function stopDrag() {
  isDragging.value = false
  document.removeEventListener('mousemove', onDrag)
  document.removeEventListener('mouseup', stopDrag)
}

// 生命周期钩子
onMounted(() => {
  // 初始化时聊天框是折叠的
  isChatExpanded.value = false
  
  // 添加全局事件监听器，用于处理全屏PDF查看
  document.addEventListener('keydown', (e) => {
    // 按ESC键关闭全屏PDF
    if (e.key === 'Escape') {
      const overlay = document.querySelector('.pdf-fullscreen-overlay')
      if (overlay) {
        document.body.removeChild(overlay)
        document.body.style.overflow = 'auto'
      }
    }
  })
})
</script>

<template>
  <div class="container">
    <!-- 顶部导航 -->
    <div class="header">
      <div class="header-left">
        <span class="header-title">AI智能研判</span>
        <span class="header-title">案件总览</span>
        <span class="header-title active">程序审查</span>
        <span class="header-title">证据审查</span>
        <span class="header-title">案件分析</span>
      </div>
      <div class="header-right">
        <button class="header-btn">关闭通道</button>
        <button class="header-btn">导出</button>
        <button class="header-btn">管理入口</button>
        <span class="header-user">欢迎回来，管理员</span>
      </div>
    </div>

    <!-- 主体内容 -->
    <div class="main-content">
      <!-- 左侧阶段菜单 -->
      <div class="left-panel">
        <div class="stage-menu">
          <div v-for="stage in stages" :key="stage.id" class="stage-item">
            <div class="stage-header" @click="toggleStage(stage.id)">
              <span class="stage-arrow">{{ stage.expanded ? '▼' : '▶' }}</span>
              <span class="stage-name">{{ stage.name }}</span>
            </div>
            <div v-if="stage.expanded" class="stage-submenu">
              <div v-for="item in stage.items" :key="item.id" 
                class="stage-subitem" 
                :class="{ active: selectedStage === item.id }"
                @click="selectStageItem(item)">
                {{ item.name }}
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 右侧文档区域 -->
      <div class="right-panel">
        
        <!-- 材料上传与生成页面 -->
        <div v-if="selectedStage === 'materials_upload'" class="document-preview">
          <div class="preview-container">
              <div class="preview-header">
                <h3>上传监督检查记录与责令整改通知书</h3>
              </div>
              
              <div class="documents-upload-container">
              <!-- 监督检查记录上传 -->
              <div class="document-upload-item">
                <div class="document-upload-header">
                  <h4>监督检查记录</h4>
                  <span v-if="uploadStatus.supervision_record.status === 'success'" class="upload-status-badge success">✓ 已上传</span>
                  <span v-else-if="uploadStatus.supervision_record.status === 'uploading'" class="upload-status-badge uploading">⟳ 上传中</span>
                  <span v-else-if="uploadStatus.supervision_record.status === 'error'" class="upload-status-badge error">✗ 上传失败</span>
                  <span v-else class="upload-status-badge">○ 待上传</span>
                </div>
                <div class="upload-area" 
                     @dragover.prevent 
                     @drop.prevent="handleFileUpload('supervision_record', $event.dataTransfer.files)">
                  <div class="upload-content">
                    <div class="upload-icon">📤</div>
                    <p>拖放文件到此处上传</p>
                    <p>或</p>
                    <label class="upload-btn">
                      <input type="file" accept=".pdf" @change="handleFileUpload('supervision_record', $event.target.files)" style="display: none;">
                      选择文件
                    </label>
                  </div>
                  <div v-if="uploadStatus.supervision_record.status === 'uploading'" class="upload-progress">
                    <div class="progress-bar" :style="{ width: uploadStatus.supervision_record.progress + '%' }"></div>
                    <span>{{ uploadStatus.supervision_record.progress }}%</span>
                  </div>
                  <div v-else-if="uploadStatus.supervision_record.status === 'success'" class="upload-success">
                    ✓ 上传成功
                    <button 
                      v-if="uploadStatus.supervision_record.file" 
                      @click="downloadFile(URL.createObjectURL(uploadStatus.supervision_record.file))" 
                      class="download-btn small">下载</button>
                  </div>
                  <div v-else-if="uploadStatus.supervision_record.status === 'error'" class="upload-error">
                    ✗ 上传失败，请重试
                  </div>
                </div>
              </div>
              
              <!-- 责令整改通知书上传 -->
              <div class="document-upload-item">
                <div class="document-upload-header">
                  <h4>责令整改通知书</h4>
                  <span v-if="uploadStatus.correction_order.status === 'success'" class="upload-status-badge success">✓ 已上传</span>
                  <span v-else-if="uploadStatus.correction_order.status === 'uploading'" class="upload-status-badge uploading">⟳ 上传中</span>
                  <span v-else-if="uploadStatus.correction_order.status === 'error'" class="upload-status-badge error">✗ 上传失败</span>
                  <span v-else class="upload-status-badge">○ 待上传</span>
                </div>
                <div class="upload-area" 
                     @dragover.prevent 
                     @drop.prevent="handleFileUpload('correction_order', $event.dataTransfer.files)">
                  <div class="upload-content">
                    <div class="upload-icon">📤</div>
                    <p>拖放文件到此处上传</p>
                    <p>或</p>
                    <label class="upload-btn">
                      <input type="file" accept=".pdf" @change="handleFileUpload('correction_order', $event.target.files)" style="display: none;">
                      选择文件
                    </label>
                  </div>
                  <div v-if="uploadStatus.correction_order.status === 'uploading'" class="upload-progress">
                    <div class="progress-bar" :style="{ width: uploadStatus.correction_order.progress + '%' }"></div>
                    <span>{{ uploadStatus.correction_order.progress }}%</span>
                  </div>
                  <div v-else-if="uploadStatus.correction_order.status === 'success'" class="upload-success">
                    ✓ 上传成功
                    <button 
                      v-if="uploadStatus.correction_order.file" 
                      @click="downloadFile(URL.createObjectURL(uploadStatus.correction_order.file))" 
                      class="download-btn small">下载</button>
                  </div>
                  <div v-else-if="uploadStatus.correction_order.status === 'error'" class="upload-error">
                    ✗ 上传失败，请重试
                  </div>
                </div>
              </div>
            </div>
            
            <!-- 生成材料按钮 -->
            <div class="generate-btn-container">
              <button 
                class="generate-btn"
                :class="{ disabled: !canGenerateMaterials }"
                :disabled="!canGenerateMaterials"
                @click="generateMaterials"
              >
                生成材料
              </button>
            </div>
            
            <!-- 提示信息 -->
            <div class="upload-tips">
              <p>💡 提示：请先上传监督检查记录和责令整改通知书，两个文件都上传成功后才能点击"生成材料"按钮。</p>
            </div>
          </div>
        </div>
        
        <!-- 其他文档预览 -->
        <div v-else-if="previewDocument" class="document-preview">
          <div class="preview-container">
            <div class="preview-header">
              <h3>{{ previewDocument.name }}</h3>
              <span class="document-type">{{ previewDocument.type.toUpperCase() }}</span>
            </div>
            
            <div class="preview-content">
              <div v-if="previewDocument.type === 'pdf'" class="pdf-preview">
                <div class="pdf-frame-container">
                  <iframe 
                    v-if="previewDocument.filePath" 
                    :src="previewDocument.filePath" 
                    class="pdf-frame"
                    title="PDF预览">
                  </iframe>
                  <div v-else class="pdf-fallback">
                    <p>无法预览此文件</p>
                    <button class="preview-btn" @click="downloadFile(previewDocument.filePath)">下载文件</button>
                  </div>
                </div>
              </div>
              
              <div v-else-if="previewDocument.type === 'docx'" class="docx-preview">
                <div ref="docxContainer" class="docx-container">
                  <!-- Word文档将在此处渲染 -->
                </div>
              </div>
              
              <div v-else class="no-document-selected">
                <p>不支持的文件类型</p>
              </div>
            </div>
          </div>
        </div>
        
        <!-- 默认显示 -->
        <div v-else class="document-preview">
          <div class="preview-container">
            <div class="preview-content">
              <div class="no-document-selected">
                <p>请从左侧菜单选择一个文档</p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 底部对话框 -->
    <div class="chat-container" :class="{ 'chat-expanded': isChatExpanded }" :style="{ height: isChatExpanded ? chatHeight + 'px' : '40px' }">
      <!-- 拖动条 -->
      <div class="chat-resize-handle" v-if="isChatExpanded" @mousedown="startDrag"></div>
      
      <!-- 聊天头部 -->
      <div class="chat-header" @click="toggleChat">
        <div class="chat-title">
          <i class="chat-icon">🤖</i>
          <h4>AI智能问答</h4>
        </div>
        <div class="chat-actions">
          <span class="toggle-icon">{{ isChatExpanded ? '▼' : '▲' }}</span>
          <button v-if="isChatExpanded" class="action-icon" @click.stop>📋</button>
          <button v-if="isChatExpanded" class="action-icon" @click.stop>⚙️</button>
        </div>
      </div>
      
      <!-- 聊天内容区域 -->
      <div v-show="isChatExpanded" class="chat-content">
        <div class="chat-messages">
          <div v-for="(msg, index) in chatMessages" :key="index" 
            class="chat-message" 
            :class="{ 'user-message': msg.sender === 'user', 'system-message': msg.sender === 'system' }">
            <div class="message-avatar">
              {{ msg.sender === 'user' ? '👤' : '🤖' }}
            </div>
            <div class="message-bubble">
              <div class="message-content">{{ msg.content }}</div>
              <div class="message-time">{{ new Date().toLocaleTimeString([], {hour: '2-digit', minute:'2-digit'}) }}</div>
            </div>
          </div>
        </div>
        
        <!-- 输入区域 -->
        <div class="chat-input-area">
          <input 
            type="text" 
            v-model="chatInput" 
            placeholder="输入您的问题或指令..." 
            class="chat-input"
            @keyup.enter="sendMessage">
          <button @click="sendMessage" class="send-btn">
            <span class="send-icon">📤</span>
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.container {
  display: flex;
  flex-direction: column;
  height: 100vh;
  font-family: 'Microsoft YaHei', sans-serif;
  background-color: #f5f7fa;
  overflow: hidden;
}

/* 响应式布局适配 */
@media (max-width: 1200px) {
  .left-panel {
    width: 200px;
  }
}

@media (max-width: 992px) {
  .header-left {
    gap: 15px;
  }
  
  .header-title {
    font-size: 14px;
  }
}

@media (max-width: 768px) {
  .left-panel {
    width: 180px;
  }
  
  .header {
    padding: 0 10px;
  }
  
  .header-btn {
    padding: 5px 10px;
    font-size: 12px;
  }
}

/* 顶部导航 */
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 20px;
  height: 50px;
  background-color: #fff;
  border-bottom: 1px solid #e1e8ed;
}

.header-left {
  display: flex;
  gap: 20px;
}

.header-title {
  padding: 5px 10px;
  cursor: pointer;
  color: #666;
}

.header-title.active {
  color: #1890ff;
  font-weight: bold;
  border-bottom: 2px solid #1890ff;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 15px;
}

.header-btn {
  padding: 5px 15px;
  background-color: #f0f0f0;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  cursor: pointer;
}

.header-user {
  color: #666;
}

/* 主体内容 */
.main-content {
  display: flex;
  flex: 1;
  overflow: hidden;
}

/* 左侧阶段菜单 */
.left-panel {
  width: 220px;
  background-color: #fff;
  border-right: 1px solid #e1e8ed;
  overflow-y: auto;
}

.stage-menu {
  padding: 10px 0;
}

.stage-item {
  margin-bottom: 5px;
}

.stage-header {
  display: flex;
  align-items: center;
  padding: 10px 20px;
  cursor: pointer;
  font-weight: bold;
  color: #333;
}

.stage-header:hover {
  background-color: #f5f5f5;
}

.stage-arrow {
  margin-right: 10px;
  font-size: 12px;
}

.stage-submenu {
  background-color: #fafafa;
}

.stage-subitem {
  padding: 8px 40px;
  cursor: pointer;
  color: #666;
}

.stage-subitem:hover {
  background-color: #f0f0f0;
}

.stage-subitem.active {
  background-color: #e6f7ff;
  color: #1890ff;
  border-right: 3px solid #1890ff;
}

/* 右侧文档区域 */
.right-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

/* Word文档预览容器样式 */
.docx-container {
  flex: 1;
  width: 100%;
  overflow-y: auto;
  padding: 20px;
  background-color: white;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.05);
}

/* 适配docx-preview库渲染的内容 */
.docx-rendered {
  max-width: 210mm;
  margin: 0 auto;
  padding: 2cm;
  box-shadow: 0 0 10px rgba(0, 0, 0, 0.1);
  background-color: white;
}

/* Word文档操作按钮 */
.docx-actions {
  padding: 15px;
  text-align: center;
  border-top: 1px solid #e8e8e8;
  background-color: #fafafa;
}

/* 确保Word文档内容正确显示 */
.docx-container h1, .docx-container h2, .docx-container h3,
.docx-container h4, .docx-container h5, .docx-container h6 {
  color: #333;
  margin-top: 1.5em;
  margin-bottom: 0.5em;
}

.docx-container p {
  margin-bottom: 1em;
  line-height: 1.6;
}

/* 文档预览区域 */
.document-preview {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: #fff;
  margin: 15px;
  border-radius: 4px;
  overflow: hidden;
}

.preview-container {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.preview-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 15px;
  border-bottom: 1px solid #e1e8ed;
  background-color: #fafafa;
}

.preview-header h3 {
  margin: 0;
  color: #333;
  font-size: 16px;
}

.document-type {
  padding: 5px 10px;
  background-color: #e6f7ff;
  color: #1890ff;
  border-radius: 4px;
  font-size: 12px;
}

.preview-content {
  flex: 1;
  display: flex;
  justify-content: center;
  align-items: center;
  overflow: hidden;
  padding: 20px;
}

.pdf-preview, .docx-preview {
  width: 100%;
  height: 100%;
  display: flex;
  justify-content: center;
  align-items: center;
}

.pdf-frame-container {
  width: 100%;
  height: 100%;
  display: flex;
  justify-content: center;
  align-items: center;
}

.pdf-frame {
  width: 100%;
  height: 100%;
  border: 1px solid #e1e8ed;
  border-radius: 4px;
}

.pdf-fallback {
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  padding: 20px;
  text-align: center;
  background-color: #f9f9f9;
  border-radius: 4px;
  height: 100%;
  width: 100%;
}

.preview-btn {
  margin-top: 15px;
  margin-right: 10px;
  padding: 8px 20px;
  background-color: #52c41a;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
}

.preview-btn:hover {
  background-color: #73d13d;
}

/* PDF全屏查看样式 */
.pdf-fullscreen-overlay {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background-color: rgba(0, 0, 0, 0.9);
  z-index: 9999;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 20px;
  box-sizing: border-box;
}

.pdf-fullscreen-viewer {
  width: 95%;
  height: 95%;
  border: none;
  background-color: white; /* 确保PDF背景是白色的 */
  box-shadow: 0 0 30px rgba(0, 0, 0, 0.5);
}

.pdf-fullscreen-close {
  position: absolute;
  top: 20px;
  right: 20px;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background-color: #fff;
  color: #333;
  font-size: 24px;
  border: none;
  cursor: pointer;
  display: flex;
  justify-content: center;
  align-items: center;
  box-shadow: 0 0 10px rgba(0, 0, 0, 0.3);
  z-index: 10000; /* 确保按钮在最上层 */
  transition: all 0.2s ease;
}

.pdf-fullscreen-close:hover {
  background-color: #f0f0f0;
  transform: scale(1.1);
}

/* PDF工具栏 */
.pdf-toolbar {
  display: flex;
  gap: 10px;
  padding: 10px;
  background-color: #f0f0f0;
  border-bottom: 1px solid #ddd;
}

.toolbar-btn {
  padding: 5px 10px;
  background-color: #1890ff;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}

.toolbar-btn:hover {
  background-color: #40a9ff;
}

.docx-frame {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  text-align: center;
  padding: 20px;
  background-color: #f9f9f9;
  border-radius: 4px;
}

.docx-info {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 15px;
}

.docx-actions {
  display: flex;
  gap: 10px;
  margin-top: 10px;
}

.upload-area {
  width: 100%;
  min-height: 200px;
  border: 2px dashed #ccc;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  padding: 20px;
  box-sizing: border-box;
  transition: all 0.3s;
}

.upload-area:hover {
  border-color: #1890ff;
  background-color: #f0f7ff;
}

.upload-content {
  text-align: center;
  margin-bottom: 20px;
}

.upload-content p {
  color: #333;
  margin-bottom: 8px;
}

.upload-icon {
  font-size: 48px;
  margin-bottom: 10px;
  color: #1890ff;
}

.upload-btn {
  padding: 8px 16px;
  background-color: #1890ff;
  color: white;
  border-radius: 4px;
  cursor: pointer;
  transition: background-color 0.3s;
}

.upload-btn:hover {
  background-color: #40a9ff;
}

.upload-progress {
  width: 80%;
  height: 20px;
  background-color: #f0f0f0;
  border-radius: 10px;
  overflow: hidden;
  margin-top: 10px;
}

.progress-bar {
  height: 100%;
  background-color: #52c41a;
  transition: width 0.3s;
}

.upload-success {
  color: #52c41a;
  font-weight: bold;
  margin-top: 10px;
}

.preview-placeholder,
.no-document-selected {
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  text-align: center;
  color: #999;
}

.preview-placeholder p,
.no-document-selected p {
  margin: 5px 0;
}

.download-btn {
  margin: 0;
  padding: 6px 16px;
  background-color: #1890ff;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}

.upload-error {
  color: #ff4d4f;
  font-weight: bold;
  margin-top: 10px;
}

.download-btn:hover {
  background-color: #40a9ff;
}

/* 生成材料按钮容器 */
.generate-btn-container {
  display: flex;
  justify-content: center;
  padding: 10px 0;
}

/* 生成材料按钮 */
.generate-btn {
  padding: 12px 48px;
  background-color: #52c41a;
  color: white;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 16px;
  font-weight: bold;
  transition: background-color 0.3s;
  min-width: 200px;
}

.generate-btn:hover:not(.disabled) {
  background-color: #73d13d;
}

.generate-btn.disabled {
  background-color: #d9d9d9;
  cursor: not-allowed;
}

/* 文档上传容器 */
.documents-upload-container {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
  padding: 20px;
  max-height: 400px;
  align-self: center;
  width: 100%;
  box-sizing: border-box;
}

/* 确保文件上传区域在小屏幕上正确显示 */
@media (max-width: 768px) {
  .documents-upload-container {
    grid-template-columns: 1fr;
  }
}

.document-upload-item {
  background-color: #fafafa;
  border-radius: 8px;
  padding: 15px;
  border: 1px solid #e8e8e8;
}

.document-upload-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 15px;
}

.document-upload-header h4 {
  margin: 0;
  color: #333;
  font-size: 16px;
}

/* 上传状态徽章 */
.upload-status-badge {
  padding: 4px 10px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: bold;
}

.upload-status-badge.success {
  background-color: #f6ffed;
  color: #52c41a;
  border: 1px solid #b7eb8f;
}

.upload-status-badge.uploading {
  background-color: #fff7e6;
  color: #fa8c16;
  border: 1px solid #ffd591;
}

.upload-status-badge.error {
  background-color: #fff1f0;
  color: #ff4d4f;
  border: 1px solid #ffccc7;
}

.upload-status-badge {
  background-color: #f0f0f0;
  color: #666;
  border: 1px solid #d9d9d9;
}

/* 提示信息 */
.upload-tips {
  padding: 15px 20px;
  background-color: #e6f7ff;
  color: #1890ff;
  border-top: 1px solid #bae7ff;
  font-size: 14px;
  margin-top: auto;
  width: 100%;
  box-sizing: border-box;
}

.upload-tips p {
  margin: 0;
}

/* 小尺寸下载按钮 */
.download-btn.small {
  margin-left: 10px;
  padding: 4px 12px;
  font-size: 12px;
  background-color: #1890ff;
}

.download-btn.small:hover {
  background-color: #40a9ff;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .documents-upload-container {
    grid-template-columns: 1fr;
  }
}

.search-bar {
  padding: 15px;
  background-color: #fff;
  border-bottom: 1px solid #e1e8ed;
}

.search-input {
  width: 100%;
  padding: 8px 15px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  font-size: 14px;
}

.case-list {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 15px;
}

.case-tabs {
  display: flex;
  gap: 10px;
  margin-bottom: 15px;
}

.tab {
  padding: 8px 20px;
  background-color: #fff;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  cursor: pointer;
  color: #666;
}

.tab.active {
  background-color: #1890ff;
  color: #fff;
  border-color: #1890ff;
}

.case-grid {
  flex: 1;
  overflow-y: auto;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 15px;
}

.case-item {
  background-color: #fff;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  padding: 15px;
  cursor: pointer;
  transition: all 0.3s;
}

.case-item:hover {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.case-item.active {
  border-color: #1890ff;
  box-shadow: 0 0 0 2px rgba(24, 144, 255, 0.2);
}

.case-number {
  font-weight: bold;
  color: #1890ff;
  margin-bottom: 10px;
}

.case-name {
  font-weight: bold;
  margin-bottom: 8px;
  color: #333;
}

.case-time {
  font-size: 12px;
  color: #666;
  margin-bottom: 5px;
}

.case-description {
  font-size: 12px;
  color: #888;
  margin-top: 10px;
  line-height: 1.5;
}

/* 案件详情 */
.case-detail {
  background-color: #fff;
  border-top: 1px solid #e1e8ed;
  padding: 15px;
  max-height: 400px;
  overflow-y: auto;
}

.detail-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 15px;
}

.detail-header h3 {
  margin: 0;
  color: #333;
}

.detail-actions {
  display: flex;
  gap: 10px;
}

.action-btn {
  padding: 5px 15px;
  background-color: #f0f0f0;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}

.detail-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.form-row {
  display: flex;
  gap: 15px;
  flex-wrap: wrap;
}

.form-item {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 200px;
}

.form-item.full-width {
  min-width: 100%;
}

.form-item label {
  font-size: 12px;
  color: #666;
  margin-bottom: 5px;
}

.form-item span {
  font-size: 14px;
  color: #333;
}

.case-highlight {
  color: #1890ff;
  font-weight: bold;
}

/* 底部对话框 */
.chat-container {
  position: relative;
  background-color: #f9fafc;
  border-top: 1px solid #e1e8ed;
  display: flex;
  flex-direction: column;
  box-shadow: 0 -2px 10px rgba(0, 0, 0, 0.05);
  transition: height 0.3s ease;
  overflow: hidden;
}

.chat-expanded {
  border-top: 1px solid #1890ff;
}

.chat-resize-handle {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 5px;
  cursor: ns-resize;
  background-color: transparent;
  z-index: 100;
}

.chat-resize-handle:hover {
  background-color: rgba(24, 144, 255, 0.1);
}

.chat-header {
  padding: 8px 15px;
  border-bottom: 1px solid #eaedf1;
  display: flex;
  justify-content: space-between;
  align-items: center;
  background-color: #fff;
  cursor: pointer;
  transition: background-color 0.2s;
}

.chat-header:hover {
  background-color: #f0f7ff;
}

.chat-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.chat-icon {
  font-size: 16px;
  color: #1890ff;
  font-style: normal;
}

.chat-header h4 {
  margin: 0;
  color: #333;
  font-size: 14px;
  font-weight: 600;
}

.chat-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.toggle-icon {
  font-size: 12px;
  color: #666;
  transition: transform 0.3s;
}

.chat-expanded .toggle-icon {
  transform: rotate(180deg);
}

.action-icon {
  background: none;
  border: none;
  font-size: 14px;
  cursor: pointer;
  padding: 2px;
  opacity: 0.7;
  transition: opacity 0.2s;
}

.action-icon:hover {
  opacity: 1;
}

.chat-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: #f9fafc;
  overflow: hidden;
}

.chat-messages {
  flex: 1;
  padding: 10px 15px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chat-message {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  max-width: 85%;
}

.message-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: flex;
  justify-content: center;
  align-items: center;
  font-size: 14px;
  flex-shrink: 0;
}

.message-bubble {
  padding: 8px 12px;
  border-radius: 12px;
  position: relative;
}

.message-content {
  color: #333;
  line-height: 1.5;
  font-size: 13px;
  word-break: break-word;
}

.message-time {
  font-size: 10px;
  color: #999;
  margin-top: 4px;
  text-align: right;
}

.user-message {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.user-message .message-bubble {
  background-color: #e6f7ff;
  border: 1px solid #bae7ff;
  border-bottom-right-radius: 2px;
}

.system-message .message-bubble {
  background-color: #fff;
  border: 1px solid #eaedf1;
  border-bottom-left-radius: 2px;
}

.chat-input-area {
  display: flex;
  gap: 10px;
  padding: 10px 15px;
  border-top: 1px solid #eaedf1;
  background-color: #fff;
}

.chat-input {
  flex: 1;
  padding: 8px 15px;
  border: 1px solid #d9d9d9;
  border-radius: 18px;
  font-size: 13px;
  transition: border-color 0.3s;
  background-color: #f5f7fa;
}

.chat-input:focus {
  outline: none;
  border-color: #1890ff;
  box-shadow: 0 0 0 2px rgba(24, 144, 255, 0.1);
  background-color: #fff;
}

.send-btn {
  width: 36px;
  height: 36px;
  background-color: #1890ff;
  color: #fff;
  border: none;
  border-radius: 50%;
  cursor: pointer;
  display: flex;
  justify-content: center;
  align-items: center;
  transition: background-color 0.3s;
}

.send-btn:hover {
  background-color: #40a9ff;
}

.send-icon {
  font-size: 14px;
}
</style>