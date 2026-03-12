package aicleaner;

import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversation;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversationParam;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversationResult;
import com.alibaba.dashscope.common.MultiModalMessage;
import com.alibaba.dashscope.common.Role;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class AICleanerDemo {

    // 填入你的真实 API Key ！！！
    static String apiKey = "sk-xxx";
    
    //  自定义文件夹路径
    static String SOURCE_DIR = "D:/old"; 
    static String TARGET_DIR = "D:/new"; 
    
    //  线程安全的计数器，防止多个工人同时数数报错
    static AtomicInteger imageCount = new AtomicInteger(0);
    
    // 核心：并发线程（3个）
    static ExecutorService executor = Executors.newFixedThreadPool(3);

    public static void main(String[] args) {
        File sourceFolder = new File(SOURCE_DIR);
        if (!sourceFolder.exists() || !sourceFolder.isDirectory()) {
            System.err.println("❌ 找不到原始文件夹，请检查路径！");
            return;
        }

        System.out.println("🚀 启动【多线程并发】全盘扫描模式！3个赛博工人已就位...");
        long startTime = System.currentTimeMillis();

        // 瞬间遍历所有文件，把任务全部分发给工人
        processFolder(sourceFolder);

        // 停止接单，手头的活全干完下播
        executor.shutdown();
        
        // 主线程在这里挂机当监工，每隔一秒看看工人们是不是全干完了
        while (!executor.isTerminated()) {
            try {
                Thread.sleep(1000); 
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }

        long endTime = System.currentTimeMillis();
        System.out.println("\n🎉 爆肝完毕！共处理 " + imageCount.get() + " 张图片。");
        System.out.println("⏱️ 流水线总耗时: " + (endTime - startTime) / 1000 + " 秒！");
    }

    public static void processFolder(File folder) {
        File[] files = folder.listFiles();
        if (files == null) return; 

        for (File file : files) {
            if (file.isDirectory()) {
                processFolder(file); // 遇到文件夹继续钻
            } else {
                String fileName = file.getName().toLowerCase();
                if (fileName.endsWith(".jpg") || fileName.endsWith(".png") || fileName.endsWith(".jpeg")) {
                    
                	// 发现图片！主线程一秒都不等，直接把任务扔进线程池让工人去干！
                	executor.submit(() -> {
                	    //  找回丢失的这两行：给工人领号牌、取名字！
                	    int currentNum = imageCount.incrementAndGet();
                	    String workerName = "工人" + Thread.currentThread().getId();

                	    long fileSizeMB = file.length() / (1024 * 1024);

                	    // 1. 放宽物理拦截线：只有大于 15MB 的怪兽级原图，才直接拦截
                	    if (fileSizeMB >= 15) { 
                	        System.out.println("⚡ [" + workerName + "] 物理拦截 -> " + file.getName() + " (体积过大: " + fileSizeMB + "MB)");
                	        moveFileToCategory(file, "超大原图");
                	        return; // 结束这个小任务
                	    }

                	    System.out.println("⚡ [" + workerName + "] 正在审视第 " + currentNum + " 张 -> " + file.getName());

                	    String cloudPath = "file:///" + file.getAbsolutePath().replace("\\", "/");
                	    java.io.File tempFile = null;

                	    // 2. 【黑科技：缩略图替身机制】如果是 4MB ~ 15MB 的高清照片，给它捏个替身！
                	    if (fileSizeMB >= 4) {
                	        try {
                	            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(file);
                	            if (img != null) {
                	                // 把长宽各缩小到一半，体积直接大幅缩减
                	                int newW = img.getWidth() / 2;
                	                int newH = img.getHeight() / 2;
                	                java.awt.image.BufferedImage thumb = new java.awt.image.BufferedImage(newW, newH, java.awt.image.BufferedImage.TYPE_INT_RGB);
                	                thumb.getGraphics().drawImage(img, 0, 0, newW, newH, null);
                	                
                	                // 生成临时替身文件
                	                tempFile = java.io.File.createTempFile("ai_thumb_", ".jpg");
                	                javax.imageio.ImageIO.write(thumb, "jpg", tempFile);
                	                
                	                // 瞒天过海：把临时缩略图的路径发给阿里云！
                	                cloudPath = "file:///" + tempFile.getAbsolutePath().replace("\\", "/");
                	                System.out.println("   -> [" + workerName + "] 替身已生成，瞒天过海骗过阿里云...");
                	            }
                	        } catch (Exception e) {
                	            // 如果捏替身失败（比如图片格式不兼容），就硬着头皮发原图
                	        }
                	    }

                	    // 呼叫 AI（AI 此时看的是替身，但它浑然不知）
                	    String aiLabel = getAiLabel(cloudPath);

                	    // 【必须的扫尾工作】：把内存里那个替身删掉，绝不能留下垃圾！
                	    if (tempFile != null && tempFile.exists()) {
                	        tempFile.delete();
                	    }

                	    // 提取标签，然后移动的是【你手机里那张真正的 8MB 高清原图 file】！
                	    String cleanLabel = parseLabel(aiLabel);
                	    moveFileToCategory(file, cleanLabel);
                	    
                	    // 限流保护
                	    try {
                	        Thread.sleep(1500); 
                	    } catch (InterruptedException e) {}
                	});
                }
            }
        }
    }

    public static String getAiLabel(String imagePath) {
        //  V2.1 究极版 Prompt：加入了讽刺、黑色幽默和独特视角的判定
        String prompt = "你现在不仅仅是一个相册分类助手，你更是一位【资深摄影美学大师】和【精通互联网抽象幽默的冲浪高手】。请深度解析这张图片的“构图美感”、“光影质量”和“拍摄意图”，严格根据以下标准返回且仅返回一个标签：\n" +
                "1. 【CHAT-RECORD】：聊天记录。专门指微信、QQ、短信等社交软件的对话界面截图。\n" +
                "2. 【MEME-EMOJI】：梗图与趣味图。包含带字的表情包、网络流行梗。特别注意：如果图片带有明显的【讽刺意味】、【黑色幽默】、【地狱笑话】，或者是【极其普通的物品，但采用了夸张、荒诞、极具张力的独特视角拍摄】，明显带有主人的吐槽意图，请毫不犹豫地归入此类！\n" +
                "3. 【PORTRAIT】：人像照片。包含人物自拍、写真、合照。\n" +
                "4. 【LANDSCAPE】：高质量风景/街拍。必须具备一定的【美感、构图设计或光影氛围】。如果是随手乱拍、构图杂乱、毫无美感的街角烂泥路或糊掉的草丛，请直接打入【TRASH】。\n" +
                "5. 【KEEP-INFO】：实用信息备忘。包含文字笔记、账单、课表、文章截图、重要通知、证件等具有保留价值的信息截图。\n" +
                "6. 【TRASH】：无意义废图与随手拍。包含：误触纯色图、模糊废片、对焦失败的杂物、毫无构图与美感的无聊随手拍（如无意义的地板/墙壁）、过渡动画截图。\n" +
                "请仔细体会镜头背后的“人味儿”和“阴阳怪气”。不要输出任何解释，严格只输出这6个标签中的其中一个。";

        try {
            MultiModalConversation conv = new MultiModalConversation();
            List<Map<String, Object>> contentList = new ArrayList<>();
            Map<String, Object> imageMap = new HashMap<>();
            imageMap.put("image", imagePath);
            contentList.add(imageMap);
            Map<String, Object> textMap = new HashMap<>();
            textMap.put("text", prompt);
            contentList.add(textMap);
            MultiModalMessage message = MultiModalMessage.builder()
                    .role(Role.USER.getValue())
                    .content(contentList).build();
            MultiModalConversationParam param = MultiModalConversationParam.builder()
                    .apiKey(apiKey).model("qwen-vl-plus").messages(java.util.Collections.singletonList(message)).build();
            
            MultiModalConversationResult result = conv.call(param);
            return result.getOutput().getChoices().get(0).getMessage().getContent().toString();
        } catch (Exception e) {
            return "调用彻底失败，底层报错：" + e.getMessage(); 
        }
    }

    public static String parseLabel(String rawReply) {
        String upperReply = rawReply.toUpperCase();
        if (upperReply.contains("CHAT-RECORD")) return "聊天记录";
        if (upperReply.contains("MEME-EMOJI")) return "梗图表情包";
        if (upperReply.contains("PORTRAIT")) return "人像照片";
        if (upperReply.contains("LANDSCAPE")) return "风景照";
        if (upperReply.contains("KEEP-INFO")) return "实用备忘信息";
        if (upperReply.contains("TRASH")) return "废图回收站";
        return "未识别分类";
    }

    public static void moveFileToCategory(File sourceFile, String categoryName) {
        File targetDir = new File(TARGET_DIR + "/" + categoryName);
        if (!targetDir.exists()) {
            targetDir.mkdirs(); 
        }
        File targetFile = new File(targetDir, sourceFile.getName());
        try {
            Files.move(sourceFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("❌ 移动文件失败: " + e.getMessage());
        }
    }
}