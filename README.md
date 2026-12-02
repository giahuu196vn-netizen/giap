# SinSuit — Henshin 8 Đại Tội (Minecraft 26.2 · Java 25)

Hệ thống biến hình Kamen Rider / Baymax gồm **8 bộ giáp theo 8 Đại Tội**. Plugin điều phối toàn bộ vòng đời Henshin, Resource Pack lo hình ảnh, Data Pack chỉ lo công thức / advancement / hàm hỗ trợ.

> **Chưa được biên dịch hay chạy thử trên server thật.** Môi trường tạo ra dự án này không có JDK 25 lẫn Paper API 26.2, nên mình chỉ kiểm tra được cú pháp Java và tính hợp lệ của 103 file JSON. Xem mục **Lưu ý phiên bản** ở cuối trước khi build.

## Cấu trúc

```
sinsuit/
├── plugin/                      Maven, Java 25, paper-api 26.2
│   ├── pom.xml
│   └── src/main/
│       ├── resources/plugin.yml, config.yml
│       └── java/dev/sinsuit/
│           ├── SinSuitPlugin       entry point, giữ Settings bất biến (reload thay nguyên khối)
│           ├── Sin                 enum 8 Đại Tội: màu, particle, mảnh vỡ, nhịp (tempo)
│           ├── Settings, SinStats  cấu hình dạng record
│           ├── Items               tạo/nhận diện Belt, Core, giáp (PDC + item_model + equippable)
│           ├── HenshinManager      vòng đời: start → equip → tick → revert; attribute; effect ẩn HUD
│           ├── HenshinSequence     chuỗi biến hình 3 giai đoạn (Sloth có đoạn "lặng im")
│           ├── SkillService        passive + tuyệt kỹ Shift+F của 8 bộ
│           ├── CombatListener      giảm Sonic Boom, chống bầy đàn, hấp thụ, cleave, chặn debuff
│           ├── AuraTask            1 task toàn cục cho aura khi di chuyển
│           ├── SuitListener        kích hoạt, khoá giáp/belt, chết/thoát/đổi world
│           ├── WardenTester        spawn/dọn 1–20 Warden để test
│           ├── BossDef / BossFight / BossManager / BossListener   8 boss, 3 phase, bossbar
│           └── ArenaLayout / ArenaSnapshot   xây đấu trường + chụp/phục hồi địa hình (lưu đĩa)
│           ├── SinCommand          /sinsuit …
│           └── Fx                  tiện ích particle + Budget giới hạn số hạt
├── datapack/SinSuit_Data/       pack 107.1
├── resourcepack/SinSuit_Resources/   pack 88.0
└── tools/generate_assets.py     sinh lại toàn bộ texture/JSON của 2 pack
```

---

## 1. Bảng thiết kế 8 bộ giáp

HP/Giáp/ATK là chỉ số **cộng thêm** qua AttributeModifier (không dùng potion nên HUD sạch). Mọi con số chỉnh được trong `config.yml → stats`.
Chung cho cả 8 bộ (trừ Dục Vọng giáp thấp hơn): `Armor +30`, `Toughness +20`, `Knockback Resistance 1.0`, giảm mạnh sát thương rơi (safe fall +12), no đói vô hạn, tự xoá debuff. Hồi máu nền **khác nhau từng bộ** (nhiều bộ bằng 0, xem bảng ưu/nhược).

| # | Đại Tội · Bộ giáp | Màu chủ đạo | Max HP | ATK | Tốc độ | Sát thương nhận | Đặc quyền (passive) | Tuyệt kỹ (Shift + F, hồi 12s) | Aura khi di chuyển |
|---|---|---|---|---|---|---|---|---|---|
| 1 | **Lười Biếng** · Giáp Ngủ Say | xám xanh `#6C7A93` → tím `#B07CFF` | 500 | +30 | +5% | ×0.50 | **Thức tỉnh bùng nổ**: đứng yên ≥4s thì "ngủ say", hồi máu ×2. Khi cử động hoặc bị đánh → **thức tỉnh** 7s: sát thương ×1…×3 (theo thời gian ngủ), tốc độ +60%, sấm sét + sóng xung kích hất văng. | Thức tỉnh chủ động (chỉ khi đang ngủ say) | Ngủ: tro + mây chậm. Thức tỉnh: tia điện + END_ROD tím |
| 2 | **Tham Lam** · Giáp Kim Tham | vàng `#D4A017` | 320 | +38 | +20% | ×0.90 | Hút máu 10%; giết quái nhận XP ×2 + giáp hấp thụ | **Cướp đoạt**: AoE, hồi máu + hấp thụ theo số kẻ địch, rơi XP | Bụi vàng, WAX_ON, mưa mảnh vàng |
| 3 | **Phẫn Nộ** · Giáp Huyết Nộ | đỏ máu `#B3121B` → cam `#FF6A1F` | 320 | +55 | +18% | ×0.95 | **Cuồng nộ**: mỗi đòn/bị đánh +1 stack (tối đa 12, +6% dmg/stack, rã sau 4s). ≥10 stack → cleave 100% | **Nổ cuồng nộ**: sóng lửa, dmg = 18 + 6×stack, reset stack | Lửa, dung nham, khói khi ≥6 stack |
| 4 | **Ghen Tị** · Giáp Lục Kính | lục `#1F9E5A` → bạc lục `#9CFFC4` | 400 | +34 | +30% | ×0.65 | **Phản chiếu**: dội ngược 40% sát thương gốc lên kẻ tấn công | **Gương toàn phần** 4s: dội ngược 100%, nhận chỉ 10% | Xoắn ốc đôi quanh thân, bào tử |
| 5 | **Tham Ăn** · Giáp Thực Vương | cam nâu `#C26A1B` | 620 | +32 | +10% | ×0.60 | **Nuốt chửng**: hút máu 6% + 2%/kẻ địch quanh 6 block (tối đa 30%); giết quái hồi 10 HP | **Nuốt chửng**: hút kẻ địch vào, gây dmg, hồi theo số mục tiêu | Mật ong nhỏ giọt, bào tử đỏ |
| 6 | **Dục Vọng** · Giáp Nhung Yêu | hồng đậm `#C2185B` → hồng `#FF8AD0` | 260 | +34 | +30% | ×0.80 | **Mê hoặc**: kẻ đánh bạn bị Slowness+Weakness; hút máu 8% | **Mê hoặc**: kéo kẻ địch lại gần, làm yếu, hồi máu | Tim, cánh hoa anh đào |
| 7 | **Kiêu Hãnh** · Giáp Vương Giả | tím hoàng gia `#7B3FE4` → trắng `#F3E9FF` | 440 | +42 | +22% | ×0.60×0.85 | **Uy áp**: ≥80% máu thì dmg ×1.3 | **Lao vương giả**: lướt 8 block, bất tử 1.2s, đáp xuống nổ hất văng | Vòng hào quang quay trên đầu |
| 8 | **Hư Vô** · Giáp Tuyệt Vọng | đen tím `#3A2A5E` → tím `#9B6BFF` | 220 | +40 | +40% | ×0.50, tối đa 12/đòn | **Hấp thụ hư không**: 30% sát thương bị chặn tích thành "năng lượng hư vô", xả thêm vào đòn đánh kế tiếp | **Dịch chuyển hư không**: blink 14 block, bất tử 1s, chém mọi kẻ địch trên đường | Hạt bị hút ngược vào thân như hố đen |

### Ưu điểm và nhược điểm từng bộ

Nguyên tắc: không bộ nào "toàn năng". Mỗi bộ mạnh nhất ở đúng điều Đại Tội đó tượng trưng và **trả giá** bằng chính điều ngược lại. Mọi con số nằm trong `config.yml → drawbacks` và `stats`.

| Đại Tội | Ưu điểm | Nhược điểm (cơ chế thật trong code) | Cách chơi / khắc chế |
|---|---|---|---|
| **Lười Biếng** | Trâu nhất đòn lẻ (×0.50), HP 500, hồi máu ×2 khi ngủ say, thức tỉnh sát thương tới ×3 + sét | Chậm (+5%), đánh yếu và vung chậm khi chưa thức tỉnh. **Hết thức tỉnh → Kiệt sức 5s**: tốc độ −35%, sát thương ×0.7, nhận sát thương ×1.5 | Đứng yên để tích lực, bung một đợt rồi phải rút lui/né trong 5s kiệt sức |
| **Tham Lam** | Hút máu 14%, XP ×2, tuyệt kỹ hồi máu + giáp theo số kẻ địch | **Không tự hồi máu**, HP 320, nhận ×0.90 (mỏng). **Tuyệt kỹ tốn 3 cấp XP**, không đủ thì không dùng được | Phải liên tục đánh để sống; hết XP/không có quái để cướp là yếu nhất đám |
| **Phẫn Nộ** | Sát thương cao nhất (+55), cleave 70%, stack ×1.72 dmg, nổ lửa | **Trả giá bằng máu**: mỗi stack mất 0.6 HP/s (tối thiểu còn 1 HP), nhận ×0.95, không hồi máu, HP chỉ 320 | Bùng nổ nhanh rồi dọn gọn; kéo dài trận đánh là tự thiệt |
| **Ghen Tị** | Phản 40% sát thương (100% khi dùng Gương), nhận ×0.60, **càng bị vây càng mạnh** (đủ 6 kẻ địch → dame ×1.0) | **Đứng một mình chỉ ×0.55 sát thương** (cần đối thủ để ghen tị). **Sonic Boom không phản chiếu được** (nhận ×2 so với bình thường) | Mạnh trong bầy Warden, yếu khi đấu đơn |
| **Tham Ăn** | HP 620 trâu nhất, hút máu 6–30% theo số kẻ địch, giết quái hồi 10 HP | **Chậm** (+5% tốc độ, tốc đánh gốc), không hồi máu nền. **Đói khát**: không có kẻ địch trong 8 block thì mất 3 HP/s (tới sàn 30% máu) | Phải ở giữa đám đông; chạy trốn hay đánh một mục tiêu đơn lẻ thì suy kiệt |
| **Dục Vọng** | Nhanh (+30%), hút máu 10%, tuyệt kỹ kéo cả bầy lại + làm yếu | **Mong manh nhất nhóm trâu**: HP 260, giáp 20/độ cứng 10, nhận ×0.80, không hồi máu nền. **Tuyệt kỹ hiến tế 15% max HP** | Phải đánh để hút máu bù; dùng tuyệt kỹ lúc máu thấp là không được |
| **Kiêu Hãnh** | Dame ×1.3 khi ≥80% máu, nhận ×0.60×0.85, lướt bất tử 1.2s | **Sụp đổ khi bị thương**: dưới 50% máu → dame ×0.7 và nhận ×1.25, hồi chỉ 1 HP/s | Mạnh nhất khi đầy máu; bị thương nặng là nhanh chóng bị dập tắt |
| **Hư Vô** | Nhanh nhất (+40%), nhận ×0.45, tối đa 12/đòn, blink 14 block, xả năng lượng hấp thụ | **Không thể hồi máu** (mọi nguồn hồi = 0, giáp vàng hấp thụ còn 50%), **HP chỉ 220**, không hồi nền | Tránh đòn bằng blink/bất tử; trúng đủ đòn thì không có đường lui |

Điểm số xếp theo vai trò: **Tham Ăn / Lười Biếng** = tank; **Phẫn Nộ / Hư Vô** = sát thương cao, mỏng; **Ghen Tị / Kiêu Hãnh** = có điều kiện; **Tham Lam / Dục Vọng** = sống nhờ đánh. Không có bộ nào vừa trâu, vừa nhanh, vừa tự hồi mình, vừa đánh mạnh.

### Chuỗi Henshin (bám theo video tham chiếu)

Video có: chớp trắng → **ngôi sao 4 cánh** cam/vàng với vòng chấm quay quanh → tia sáng bung ra khắp nơi → **sóng xung kích** khổng lồ → mảnh vỡ tối.

| Giai đoạn | Mặc định | Hiệu ứng |
|---|---|---|
| 1 · Khóa nhịp & Tụ lực | 36 tick | Khoá di chuyển (effect ẩn icon/hạt), bất tử, nhịp tim Warden tăng tốc, 3 vòng năng lượng thu hẹp, hạt bị hút vào thân |
| 2 · Xé không gian / 4 chiều | 30 tick | Nâng người lên, Sonic Boom + sấm, **ngôi sao 4 cánh** (trái–phải–trên–dưới), vòng chấm quay quanh, sóng lan mặt đất, tia sáng toả đều |
| 3 · Bùng nổ & Khoác giáp | 26 tick | Chớp + vụ nổ, **giáp được cấp**, attribute áp dụng, cầu bùng nổ + mảnh vỡ block riêng của từng tội, sóng xung kích, title + âm thanh xác nhận |

Mỗi tội có nhịp (`tempo` trong enum `Sin`) và dấu ấn riêng: Phẫn Nộ nhanh ×0.8 với trụ lửa; Tham Ăn ×1.2 với hai hàm khép lại; Hư Vô ×1.3 với hiệu ứng sụp đổ vào tâm; Kiêu Hãnh có vương miện ánh sáng; v.v.

**Lười Biếng** có thêm `sloth-hold-ticks` (16 tick): sau giai đoạn 1 uể oải (1 vòng, tro bay, nhịp tim rất chậm) là một khoảng **lặng im gần như tuyệt đối**, rồi giai đoạn 2 bùng nổ gấp đôi (tia dài hơn, thêm 2 tia chéo, sét đánh, nhiều hạt hơn). Chính sự tương phản đó tạo cảm giác "thức tỉnh bất ngờ".

---

## 2. Sức mạnh đối đầu 10–20 Warden

Tất cả nằm trong `CombatListener` + `HenshinManager.tick`, chỉnh được ở `config.yml → combat`.

- **Sonic Boom** (`DamageCause.SONIC_BOOM`, bỏ qua giáp) nhân `0.05`, rồi nhân tiếp hệ số sát thương nhận của bộ giáp.
- **Chống bầy đàn**: mỗi 5 tick đếm số mob `Enemy` trong bán kính 14. Mỗi con giảm thêm 4.5% sát thương nhận vào, sàn 20%. Với 20 Warden hệ số này chạm sàn.
- **Trần sát thương mỗi đòn** 24 (trước giáp). Hư Vô còn bị kẹp xuống 12.
- **Hấp thụ**: 25% phần sát thương bị chặn đổi thành trái tim vàng (tối đa 80). Đây không phải potion nên không có icon trên HUD.
- **Cleave**: mỗi đòn đánh lan sang tối đa 12 kẻ địch trong 4.5 block với 40–70% sát thương (Phẫn Nộ ≥10 stack là 100%). Đây là thứ giúp *dọn* được cả bầy chứ không chỉ *trụ* được.
- **HUD sạch**: chỉ số qua `AttributeModifier`; Night Vision / Fire Resistance / Water Breathing thêm bằng `PotionEffect(type, dur, amp, ambient=true, particles=false, icon=false)`. Cả 3 tắt được trong `hidden-effects`.
- **Xoá/chặn debuff**: `EntityPotionEffectEvent` huỷ tức thì mọi effect nằm trong `debuffs.blocked` (Darkness từ Warden, Wither, Poison, Weakness, Slowness, Blindness, Mining Fatigue, Hunger, Levitation, Nausea, …), cộng thêm quét dự phòng mỗi 5 tick. Effect do chính plugin thêm (`Cause.PLUGIN`) không bị chặn.

Lưu ý: sau khi thêm nhược điểm, các bộ yếu (Hư Vô, Dục Vọng, Tham Lam, Phẫn Nộ) sẽ khó trụ 20 Warden hơn nhiều; đó là chủ ý. Mình **chưa đo** được cân bằng thực tế vì chưa chạy server. Ước lượng trên giấy: Warden 500 HP × 20 = 10 000 HP, ATK +36 cộng cleave khiến mỗi đòn trúng khoảng 3–5 con, nên dọn trong vòng một đến hai phút. Hãy chỉnh `stats` và `combat` sau khi test (bật `debug: true` để log từng đòn nhận vào).

---

## 3. Tối ưu hiệu năng & chống rò rỉ

- **Chỉ 2 task toàn cục thường trực** (tick duy trì + aura). Chuỗi henshin và vòng sóng của tuyệt kỹ là task ngắn hạn tự huỷ khi xong; không có task aura theo từng người.
- Aura chạy mỗi 3 tick, tối đa 14 hạt/người; đứng yên chỉ phát 30% số lần với 1/4 số hạt.
- `Fx.Budget` giới hạn hạt mỗi tick (chuỗi henshin: 240).
- Số kẻ địch quanh người được **cache** mỗi 5 tick thay vì quét lại ở mỗi sự kiện sát thương.
- Giải biến / thoát / chết / đổi world → huỷ `sequenceTask`, xoá khỏi map, gỡ attribute, trả giáp. `onDisable` gỡ giáp mọi người chơi.
- **Chống mất đồ khi crash**: giáp gốc được lưu vào PDC của người chơi (`ItemStack.serializeItemsAsBytes`). Khi vào lại, `onJoin` trả giáp, gỡ attribute mồ côi và dọn bản sao giáp SinSuit trong kho.

---

## 4. Resource Pack (`pack_format` 88.0)

Resource Pack là nơi **duy nhất** quyết định hình ảnh. Data Pack không chứa model/texture nào.

```
SinSuit_Resources/
├── pack.mcmeta                                   min_format/max_format = [88, 0]
├── pack.png
└── assets/sinsuit/
    ├── equipment/<sin>.json                      model giáp mặc trên người (humanoid + humanoid_leggings)
    ├── textures/entity/equipment/
    │   ├── humanoid/<sin>.png                    64×32: mũ, giáp ngực, tay, giày
    │   └── humanoid_leggings/<sin>.png           64×32: quần + thắt lưng
    ├── items/<id>.json                           item definition (trỏ tới model)
    ├── models/item/<id>.json                     parent item/generated
    └── textures/item/<id>.png                    icon 16×16
```

**Cách liên kết với plugin** (đã khớp trong `Items.java`):

| Vật phẩm | `item_model` | `equippable.asset_id` |
|---|---|---|
| Belt | `sinsuit:henshin_belt` | — |
| Core | `sinsuit:core_<sin>` | — |
| Giáp | `sinsuit:<sin>_<helmet\|chestplate\|leggings\|boots>` | `sinsuit:<sin>` → `equipment/<sin>.json` |

Plugin đặt `item_model` và `equippable` qua `ItemMeta`, nên chỉ cần pack này được client tải là đủ; không cần CustomModelData.

**Về texture**: do script sinh, theo phong cách giáp rèn nặng/gunmetal tối với viền và hoạ tiết sáng theo từng tội (yếm nhìn, bánh thắt lưng, biểu tượng riêng trên ngực: mắt khép, đồng xu, ngọn lửa, kim cương gương, miệng răng, tim, vương miện, vòng rỗng). Đây là **bản dùng được ngay, chưa phải mỹ thuật hoàn chỉnh**. Hình dạng giáp 3D vẫn là hình dạng giáp vanilla (texture chỉ phủ lên). Muốn sừng, gai, vai to thì cần thêm model giáp riêng.
Hãy thay file PNG bằng bản vẽ tay, giữ nguyên tên/đường dẫn thì plugin không cần sửa.

## 5. Data Pack (`pack_format` 107.1)

```
SinSuit_Data/
├── pack.mcmeta                                   min_format/max_format = [107, 1]
└── data/sinsuit/
    ├── advancement/henshin.json                  plugin tự cấp khi biến hình lần đầu
    ├── predicate/wearing_sin_suit.json           kiểm tra đang mặc giáp (cho map/command block)
    └── function/
        ├── give_belt / give_cores / give_all     đưa đồ khớp PDC của plugin
        └── test/wardens_10, wardens_20, clear_wardens
```

Các hàm `give` ghi `custom_data.PublicBukkitValues` (`sinsuit:item`, `sinsuit:sin`), chính là chỗ Bukkit lưu PDC, nên đồ lấy từ recipe/function được plugin nhận diện y hệt đồ do plugin tạo. **Plugin chạy được kể cả khi không cài Data Pack** (chỉ mất advancement và hàm hỗ trợ). Data Pack **không còn công thức chế tạo**: Belt/Sigil cấp bằng lệnh, Core chỉ từ boss.

---

## 6. Build & cài đặt

Yêu cầu: **JDK 25**, Maven 3.9+.

```bash
cd plugin
mvn -q clean package
# -> target/SinSuit-1.0.0.jar
```

Cài:
1. Chép `SinSuit-1.0.0.jar` vào `plugins/` của server Paper 26.2 chạy Java 25, khởi động server.
2. Chép thư mục `datapack/SinSuit_Data` vào `world/datapacks/`, rồi `/reload` (hoặc khởi động lại).
3. Nén `resourcepack/SinSuit_Resources` thành zip (file `pack.mcmeta` nằm ngay gốc zip), đặt vào `server.properties`:
   ```
   resource-pack=<URL tới file zip>
   resource-pack-sha1=<sha1 của file zip>
   require-resource-pack=true
   ```
   Hoặc để client dùng thủ công: chép vào `resourcepacks/`.
4. Sinh lại asset nếu cần: `python3 tools/generate_assets.py` (cần Pillow + numpy).

## 7. Lệnh test nhanh

Cần quyền `sinsuit.admin` (op mặc định). Bí danh: `/henshin`, `/ss`.

```text
/sinsuit give kit                  # Belt + đủ 8 Core + 8 Sigil
/sinsuit give sigil <sin|all>      # Sigil khiêu chiến boss
/sinsuit boss <sin|abort|list>     # dựng đấu trường + boss ở khối bạn nhìn
/sinsuit give belt [player]
/sinsuit give core <sin|all> [player]
/sinsuit list                      # 8 dạng: sloth greed wrath envy gluttony lust pride void
/sinsuit henshin <sin> [player]    # biến hình thẳng, bỏ qua Belt/Core/cooldown
/sinsuit revert [player]
/sinsuit info [player]
/sinsuit warden 10                 # 1–20 Warden vây quanh, mục tiêu là bạn
/sinsuit warden 20
/sinsuit clearwardens
/sinsuit reload
```

**Chơi thật**: `/sinsuit give kit` → bấm `F` để cầm Belt ở tay phụ → cầm một Core ở tay chính → **chuột phải**. Trong lúc mặc giáp: **Shift + F** dùng tuyệt kỹ, **Shift + chuột phải bằng Core** để giải biến.

**Kịch bản test 20 Warden**: tạo/đứng ở khu vực phẳng, rộng → bật `debug: true` trong `config.yml` rồi `/sinsuit reload` → `/sinsuit henshin wrath` → `/sinsuit warden 20` → quan sát log `[dmg] … raw=… -> …` và `/sinsuit info`. Thử lần lượt 8 tội để so sánh. Dọn bằng `/sinsuit clearwardens`.

Data pack thuần cũng test được mà không cần plugin: `/function sinsuit:test/wardens_20`, dọn bằng `/function sinsuit:test/clear_wardens`.

---

## 8. Boss khiêu chiến & đấu trường tự xây / tự phục hồi

**Cách chơi**: lấy **Sigil Khiêu Chiến** của một Đại Tội (`/sinsuit give sigil <sin>`), mặc giáp Henshin, **chuột phải vào một khối đất**. Plugin sẽ:

1. Kiểm tra chỗ đứng (không có rương/biển/lò trong vùng, không đè lên đấu trường khác, đủ độ cao), **chụp lại địa hình** (lưu ra `plugins/SinSuit/arenas/*.snap` trước khi đụng vào bất kỳ khối nào).
2. **Xây đấu trường** tròn bán kính 16 theo chủ đề của Đại Tội (sàn caro, ấn hiệu trung tâm, tường 7 block, 8 trụ đá có đèn, trần + tường vô hình chống bay thoát), xây dần theo lát để không lag.
3. Hiệu ứng triệu hồi (vòng ma pháp, sấm), rồi **boss xuất hiện** với thanh máu.
4. Đánh thắng hoặc thua (chết hết / hết giờ) → đếm ngược 12s (thắng) hoặc 5s (thua) → **phục hồi nguyên trạng** địa hình theo từng lát, người chơi được đưa ra chỗ đứng an toàn tính từ địa hình gốc.

| Đại Tội | Boss | Thể xác | Đấu trường | Chiêu đặc trưng |
|---|---|---|---|---|
| Lười Biếng | Kẻ Ngủ Say Ngàn Năm | Iron Golem | đá phiến sâu, đèn hồn | **Ngủ say** 5s bất tử + hồi 4% máu, rồi thức tỉnh nổ sóng xung kích + sét |
| Tham Lam | Vua Tham Lam Aurum | Piglin Brute | vàng + blackstone | **Mưa vàng**: đập xuống vị trí người chơi, hút 2 cấp XP để hồi máu |
| Phẫn Nộ | Quỷ Huyết Nộ Ignar | Ravager | gạch Nether + magma | **Trụ lửa** 6 điểm ngẫu nhiên, đốt cháy |
| Ghen Tị | Bóng Gương Ghen Tị | Vindicator | rêu + đồng oxy hoá | **Gương** 5s: nhận 30% sát thương, dội ngược 40% lên người đánh |
| Tham Ăn | Thực Vương Vô Đáy | Zoglin | tổ ong + mật | **Nuốt chửng**: hút người chơi vào rồi cắn, hồi máu theo số nạn nhân |
| Dục Vọng | Nữ Hoàng Nhung Đỏ | Evoker | bê tông hồng + gỗ anh đào | **Mê hoặc**: kéo cả nhóm lại gần rồi bung sát thương |
| Kiêu Hãnh | Quân Vương Tuyệt Đối | Wither Skeleton | thạch anh + purpur | **Phán xử**: sét giáng xuống đầu từng người sau khi báo hiệu |
| Hư Vô | Hư Vô Kẻ Gặt | Enderman | obsidian + end stone | **Hư vô giáng**: dịch chuyển ra sau lưng một người rồi đập xuống |

Chung cho cả 8: 3 phase (dưới 60% triệu hồi quân, dưới 30% **cuồng nộ**: nhanh hơn, +25% sát thương, chiêu dồn dập), chiêu **sóng xung kích** và **triệu hồi đàn em** (tối đa 6), mọi chiêu đều có **vòng báo hiệu** trước khi trúng để né được. Máu boss lớn hơn 1024 được hỗ trợ: boss có tối đa 1024 HP thực, sát thương nhận vào được chia lại.

**Phần thưởng**: XP chia đều cho người tham gia, cộng với **loot ngẫu nhiên** (3–6 lần quay trên bảng trọng số `boss.loot`: kim cương, ngọc lục bảo, netherite, táo vàng phù phép, totem, nether star…). **Core (ngọc biến hình) chỉ rơi khoảng 1%** (`boss.reward-core-chance: 0.01`) và có thông báo riêng. **Belt và Sigil không bao giờ rơi từ boss**, cũng không có công thức chế tạo: chỉ admin/console cấp bằng `/sinsuit give` (console dùng được: `sinsuit give sigil greed TenNguoiChoi`).
**An toàn cho người chơi**: chết trong đấu trường không mất đồ (`keep-inventory-in-arena`), bất tử trong lúc dựng sân/triệu hồi, không phá/đặt khối, không nổ/cháy/chảy nước trong sân, Enderman không nhặt khối, chặn ender pearl/chorus.
**An toàn cho server**: tắt server giữa trận → phục hồi đồng bộ; **crash** → lần bật sau tự phục hồi từ file `.snap` và dọn boss còn sót.

Cân bằng gợi ý: boss được chỉnh để **người mặc giáp Henshin** đánh được; người không mặc giáp chịu 22–34 sát thương gốc mỗi chiêu nên rất dễ chết. Có thể bật `boss.require-suit: true` để bắt buộc mặc giáp. Số liệu boss ở `config.yml → bosses`.

Lệnh test: `/sinsuit give kit` (đủ Belt + Core + Sigil) → `/sinsuit boss <sin>` (nhìn vào khối đất, bỏ qua Sigil/cooldown) → `/sinsuit boss list` → `/sinsuit boss abort` (dừng và phục hồi ngay).

**Giới hạn đã biết**: vùng có rương/biển/lò/spawner bị từ chối vì dữ liệu bên trong không phục hồi được; vật phẩm đang treo (khung vật phẩm, tranh) trong vùng sẽ rơi ra khi khối đỡ bị thay; thực thể thường (động vật) trong vùng không được di dời.

## Lưu ý phiên bản (đọc trước khi build)

Mình viết theo đúng thông số bạn yêu cầu (Minecraft 26.2, Java 25, data pack 107.1, resource pack 88.0), nhưng **không kiểm chứng được** các điểm sau vì không có công cụ/mạng:

1. **Tên artifact Paper**: `pom.xml` dùng `<paper.version>26.2-R0.1-SNAPSHOT</paper.version>`. Nếu Paper đặt tên bản build khác, chỉ sửa dòng đó. `api-version` trong `plugin.yml` là `'26.2'`.
2. **API Bukkit**: code dùng tên attribute/particle/enum kiểu 1.21.x (`Attribute.MAX_HEALTH`, `Particle.DUST`, `ItemMeta#setItemModel`, `EquippableComponent`, `Registry.EFFECT`, `ItemStack.serializeItemsAsBytes`…). Nếu 26.2 đổi tên cái nào, trình biên dịch sẽ báo đúng chỗ; sửa tại đó. Riêng `Particle.FLASH` đã được bọc `try/catch` vì kiểu dữ liệu của nó thay đổi theo bản.
3. **`pack.mcmeta`**: hai pack ghi theo dạng `min_format`/`max_format` với mảng `[major, minor]` (`[88, 0]`, `[107, 1]`), tức "88.0" và "107.1" bạn yêu cầu. Nếu client/server báo pack không hợp lệ, thử đổi sang dạng `"pack_format": 88` / `107` hoặc theo định dạng tài liệu chính thức của bản 26.2.
4. **Predicate** `wearing_sin_suit.json` và cú pháp SNBT trong `give_*.mcfunction` bám theo định dạng component của các bản gần đây; nếu game báo lỗi parse, đó là hai chỗ cần xem trước. Plugin không phụ thuộc vào chúng.
5. **Cân bằng** chưa được test (xem mục 2).
6. **Boss/đấu trường chưa chạy thử trên server thật**: các điểm rủi ro nhất là hiệu năng khi xây ~16k khối (chỉnh `build-blocks-per-tick`), và API `Attribute.SCALE`/`World#addPluginChunkTicket` ở bản 26.2.
