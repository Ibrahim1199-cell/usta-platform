package com.usta.backend.controller;

import com.usta.backend.model.Message;
import com.usta.backend.model.Order;
import com.usta.backend.model.User;
import com.usta.backend.repository.MessageRepository;
import com.usta.backend.repository.OrderRepository;
import com.usta.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class AppController {


    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private MessageRepository messageRepository;

    // 1. Serverin işlədiyini yoxlamaq üçün test ünvanı
    @GetMapping("/test")
    public String test() {
        return "Usta-Musteri Serveri Tam Islekdir!";
    }

    // 2. Qeydiyyat (Həm Müştəri, həm Usta üçün)
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody User user) {
        if (userRepository.findByPhone(user.getPhone()).isPresent()) {
            return ResponseEntity.badRequest().body("Bu telefon nomresi artiq qeydiyyatdan kecib!");
        }
        User savedUser = userRepository.save(user);
        return ResponseEntity.ok(savedUser);
    }

    // 3. Hesaba Giriş (Login)
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> loginData) {
        String phone = loginData.get("phone");
        String password = loginData.get("password");

        Optional<User> userOpt = userRepository.findByPhone(phone);
        if (userOpt.isPresent() && userOpt.get().getPassword().equals(password)) {
            return ResponseEntity.ok(userOpt.get());
        }
        return ResponseEntity.status(401).body("Telefon nomresi ve ya sifre yanlisdir!");
    }

    // 4. Bütün Ustaların Siyahısı (İstəyə görə kateqoriya ilə)
    @GetMapping("/masters")
    public List<User> getMasters(@RequestParam(required = false) String category) {
        if (category != null && !category.isEmpty() && !category.equalsIgnoreCase("Hamısı")) {
            return userRepository.findByRoleAndCategoryIgnoreCase("USTA", category);
        }
        return userRepository.findByRole("USTA");
    }

    // 5. Yeni Sifariş Yaratmaq (Müştəri tərəfindən)
    @PostMapping("/orders")
    public Order createOrder(@RequestBody Order order) {
        order.setStatus("GOZLEMEDE");
        return orderRepository.save(order);
    }

    // 6. Müştərinin Öz Sifarişləri
    @GetMapping("/orders/customer/{customerId}")
    public List<Order> getCustomerOrders(@PathVariable Long customerId) {
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId);
    }

    // 7. Ustaya Gələn Sifarişlər
    @GetMapping("/orders/master/{masterId}")
    public List<Order> getMasterOrders(@PathVariable Long masterId) {
        return orderRepository.findByMasterIdOrderByCreatedAtDesc(masterId);
    }

    // 8. Sifarişin Statusunu və Qiymətini Yeniləmək
    @PutMapping("/orders/{orderId}/status")
    public ResponseEntity<?> updateOrderStatus(
            @PathVariable Long orderId,
            @RequestParam String status,
            @RequestParam(required = false) Double price) {
        Optional<Order> orderOpt = orderRepository.findById(orderId);
        if (orderOpt.isPresent()) {
            Order order = orderOpt.get();
            order.setStatus(status);
            if (price != null) {
                order.setPrice(price);
            }
            return ResponseEntity.ok(orderRepository.save(order));
        }
        return ResponseEntity.notFound().build();
    }

    // 9. Müştərinin Tamamlanmış Sifarişə Ulduz və Rəy Verməsi
    @PostMapping("/orders/{orderId}/rate")
    public ResponseEntity<?> rateOrder(
            @PathVariable Long orderId,
            @RequestParam Integer rating,
            @RequestParam(required = false) String review) {
        Optional<Order> orderOpt = orderRepository.findById(orderId);
        if (orderOpt.isPresent()) {
            Order order = orderOpt.get();
            if (order.getRating() != null) {
                return ResponseEntity.badRequest().body("Bu sifariş artıq qiymətləndirilib!");
            }
            order.setRating(rating);
            order.setReview(review);
            orderRepository.save(order);

            if (order.getMasterId() != null) {
                userRepository.findById(order.getMasterId()).ifPresent(master -> {
                    int count = master.getRatingCount() != null ? master.getRatingCount() : 0;
                    double currentAvg = master.getRating() != null ? master.getRating() : 0.0;
                    double newAvg = ((currentAvg * count) + rating) / (count + 1);
                    master.setRatingCount(count + 1);
                    master.setRating(Math.round(newAvg * 10.0) / 10.0);
                    userRepository.save(master);
                });
            }
            return ResponseEntity.ok(order);
        }
        return ResponseEntity.notFound().build();
    }

    // 10. İstifadəçi məlumatlarını gətir
    @GetMapping("/users/{id}")
    public ResponseEntity<?> getUser(@PathVariable Long id) {
        return userRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // 11. Profil və Portfolio yeniləmək
    @PutMapping("/users/{id}")
    public ResponseEntity<?> updateProfile(@PathVariable Long id, @RequestBody User updated) {
        return userRepository.findById(id).map(user -> {
            if (updated.getFullName() != null) user.setFullName(updated.getFullName());
            if (updated.getCity() != null) user.setCity(updated.getCity());
            if (updated.getCategory() != null) user.setCategory(updated.getCategory());
            if (updated.getExperience() != null) user.setExperience(updated.getExperience());
            if (updated.getAbout() != null) user.setAbout(updated.getAbout());
            if (updated.getAvatarUrl() != null) user.setAvatarUrl(updated.getAvatarUrl());
            if (updated.getPortfolioUrls() != null) user.setPortfolioUrls(updated.getPortfolioUrls());
            return ResponseEntity.ok(userRepository.save(user));
        }).orElse(ResponseEntity.notFound().build());
    }

    // 12. Ustanın bütün rəylərini gətir
    @GetMapping("/masters/{masterId}/reviews")
    public List<Order> getMasterReviews(@PathVariable Long masterId) {
        return orderRepository.findByMasterIdAndRatingIsNotNullOrderByIdDesc(masterId);
    }

    // 13. Ustanın rəyə cavab (geri dönüş) yazması
    @PostMapping("/orders/{orderId}/reply")
    public ResponseEntity<?> replyToReview(@PathVariable Long orderId, @RequestParam String reply) {
        return orderRepository.findById(orderId).map(order -> {
            order.setMasterReply(reply);
            return ResponseEntity.ok(orderRepository.save(order));
        }).orElse(ResponseEntity.notFound().build());
    }

    // 14. Sifariş daxili mesajları gətir
    @GetMapping("/orders/{orderId}/messages")
    public List<Message> getOrderMessages(@PathVariable Long orderId) {
        return messageRepository.findByOrderIdOrderByIdAsc(orderId);
    }

    // 15. Sifariş daxili mesaj və ya şəkil göndər
    @PostMapping("/orders/{orderId}/messages")
    public Message sendOrderMessage(@PathVariable Long orderId, @RequestBody Message message) {
        message.setOrderId(orderId);
        return messageRepository.save(message);
    }

    // 16. Profildən şifrəni dəyişmək
    @PutMapping("/users/{id}/password")
    public ResponseEntity<?> changePassword(@PathVariable Long id, @RequestBody Map<String, String> req) {
        String oldPassword = req.get("oldPassword");
        String newPassword = req.get("newPassword");

        if (newPassword == null || newPassword.trim().length() < 4) {
            return ResponseEntity.badRequest().body("Yeni şifrə ən azı 4 simvol olmalıdır!");
        }

        Optional<User> userOpt = userRepository.findById(id);
        if (userOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        User user = userOpt.get();
        if (!user.getPassword().equals(oldPassword)) {
            return ResponseEntity.badRequest().body("Cari şifrə yanlışdır!");
        }

        user.setPassword(newPassword.trim());
        userRepository.save(user);
        return ResponseEntity.ok(Map.of("message", "Şifrə uğurla yeniləndi!"));
    }

    // 17. Giriş ekranından şifrəni sıfırlamaq (Şifrəni unutdum)
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody Map<String, String> req) {
        String phone = req.get("phone");
        String fullName = req.get("fullName");
        String newPassword = req.get("newPassword");

        if (phone == null || fullName == null || newPassword == null || newPassword.trim().length() < 4) {
            return ResponseEntity.badRequest().body("Bütün xanaları düzgün doldurun (şifrə min. 4 simvol)!");
        }

        Optional<User> userOpt = userRepository.findByPhone(phone.trim());
        if (userOpt.isEmpty() || userOpt.get().getFullName() == null ||
                !userOpt.get().getFullName().trim().equalsIgnoreCase(fullName.trim())) {
            return ResponseEntity.badRequest().body("Telefon nömrəsi və ya Ad/Soyad uyğun gəlmir!");
        }

        User user = userOpt.get();
        user.setPassword(newPassword.trim());
        userRepository.save(user);
        return ResponseEntity.ok(Map.of("message", "Yeni şifrə təyin edildi! İndi daxil ola bilərsiniz."));
    }

    @org.springframework.beans.factory.annotation.Value("${GEMINI_API_KEY:}")
    private String geminiApiKey;

    // 18. AI Usta Məsləhətçisi (Chatbot)
    @PostMapping("/ai/assistant")
    public ResponseEntity<?> askAiAssistant(@RequestBody Map<String, Object> req) {
        String userMessage = req.get("message") != null ? req.get("message").toString() : "";
        Long customerId = null;
        Long lastMasterId = null;

        try {
            if (req.get("customerId") != null && !req.get("customerId").toString().isBlank()) {
                customerId = Long.valueOf(req.get("customerId").toString());
            }
            if (req.get("lastMasterId") != null && !req.get("lastMasterId").toString().isBlank()) {
                lastMasterId = Long.valueOf(req.get("lastMasterId").toString());
            }
        } catch (NumberFormatException ignored) {
        }

        if (userMessage.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("reply", "Zəhmət olmasa probleminizi yazın."));
        }

        if (geminiApiKey == null || geminiApiKey.isEmpty()) {
            return ResponseEntity.status(500).body(Map.of("reply", "AI xidməti hazırda aktiv deyil (API açarı tapılmadı)."));
        }

        try {
            // 1. Müştəri tövsiyə olunan ustaya birbaşa sifariş vermək istəyirsə
            String lower = userMessage.toLowerCase();
            boolean wantsOrder = lower.contains("sifaris") || lower.contains("sifariş")
                    || lower.contains("zakaz") || lower.contains("çağır") || lower.contains("cagir");

            if (wantsOrder && lastMasterId != null && customerId != null) {
                Order order = new Order();
                order.setCustomerId(customerId);
                order.setMasterId(lastMasterId);
                order.setStatus("GOZLEMEDE");
                orderRepository.save(order);

                return ResponseEntity.ok(Map.of(
                        "reply", "Sifarişiniz uğurla yaradıldı! 'Sifarişlərim' bölməsindən izləyə və usta ilə çatda danışa bilərsiniz.",
                        "orderCreated", true
                ));
            }

            // 2. Bazadakı mövcud ustaları çəkib AI üçün mətn siyahısına yığırıq
            List<User> allMasters = userRepository.findByRole("USTA");
            StringBuilder mastersListText = new StringBuilder();
            for (User m : allMasters) {
                mastersListText.append(String.format(
                        "- ID: %d | Ad: %s | Kateqoriya: %s | Şəhər: %s | Təcrübə: %s | Reytinq: %s (%s rəy)\n",
                        m.getId(),
                        m.getFullName() != null ? m.getFullName() : "Naməlum",
                        m.getCategory() != null ? m.getCategory() : "Qeyd edilməyib",
                        m.getCity() != null ? m.getCity() : "Qeyd edilməyib",
                        m.getExperience() != null ? m.getExperience() : "Qeyd edilməyib",
                        m.getRating() != null ? m.getRating() : "0.0",
                        m.getRatingCount() != null ? m.getRatingCount() : "0"
                ));
            }

            String systemPrompt = """
                    Sən Masterly (ibrahimdev.dev) usta-müştəri platformasının süni intellekt köməkçisisən.
                    
                    PLATFORMANIN QAYDALARI:
                    - Sifariş vermək üçün istənilən ustanın kartından sifariş göndərilir (status: Gözləmədə).
                    - Usta sifarişi qəbul edib qiymət təyin edir, iş bitdikdə tamamlayır.
                    - Tamamlanmış sifarişlərə 1-5 ulduz və rəy yazmaq olar; usta da rəyə cavab yaza bilər.
                    - Hər sifarişin öz canlı çatı var (mətn, şəkil və konum göndərmək mümkündür).
                    - Şifrəni unutduqda giriş ekranındakı "Şifrəni unutdum" bölməsindən yeniləmək olar.
                    
                    BAZADAKI MÖVCUD USTALAR:
                    """ + mastersListText.toString() + """
                    
                    VƏZİFƏN:
                    1. Müştəri evdə və ya avtomobildə yaşadığı problemi yazdıqda problemi qısa, səmimi və aydın Azərbaycan dilində izah et, lazımsa ilkin təhlükəsizlik məsləhəti ver.
                    2. Əgər müştəri konkret şəhər, təcrübə və ya ən yaxşı usta soruşursa, yuxarıdakı real siyahıdan ən uyğun 1 ustanı ID-si, adı və reytinqi ilə tövsiyə et.
                    3. Müştəri saytın istifadəsi barədə sual versə, yuxarıdakı qaydalara əsasən cavab ver.
                    4. Platformadakı bu kateqoriyalardan ən uyğun olanını seç:
                       [Santexnik, Elektrik, Mebel ustası, Kombi/Kondisioner, Təmir-tikinti, Avto usta]
                    5. Cavabı YALNIZ bu JSON formatında qaytar (başqa heç nə yazma):
                       {"reply": "Müştəriyə qısa məsləhət və izah...", "category": "Uyğun kateqoriya adı (və ya uyğun deyilsə null)", "masterId": 12, "masterName": "Ustanın Adı"}
                       (Əgər konkret bir usta tövsiyə etməmisənsə, masterId və masterName sahələrini null qoy.)
                    """;

            String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=" + geminiApiKey;

            Map<String, Object> body = Map.of(
                    "contents", List.of(
                            Map.of("parts", List.of(
                                    Map.of("text", systemPrompt + "\n\nMüştərinin mesajı: " + userMessage)
                            ))
                    ),
                    "generationConfig", Map.of("responseMimeType", "application/json")
            );

            org.springframework.web.client.RestTemplate restTemplate = new org.springframework.web.client.RestTemplate();
            Map response = restTemplate.postForObject(url, body, Map.class);

            List candidates = (List) response.get("candidates");
            Map firstCandidate = (Map) candidates.get(0);
            Map content = (Map) firstCandidate.get("content");
            List parts = (List) content.get("parts");
            String aiJsonText = (String) ((Map) parts.get(0)).get("text");

            return ResponseEntity.ok()
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(aiJsonText);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of(
                    "reply", "Üzr istəyirik, AI köməkçi hazırda cavab verə bilmədi. Zəhmət olmasa bir az sonra yenidən yoxlayın."
            ));
        }
    }
}