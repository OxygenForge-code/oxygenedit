# OxygenEdit AI Asistanı — nasıl çalışır, gizlilik, BYOK

Bu belge OxygenEdit'in AI asistanının mimarisini anlatır. Kısa özet README'dedir; burada
ayrıntılar, gizlilik modeli ve geliştirme notları var.

## Tasarım ilkesi: girişsiz

OxygenEdit'te **hesap, üyelik veya OxygenEdit sunucusu yoktur**. Yardımcının iki katmanı da
telefonun kendisinde çalışır:

1. **Çevrimdışı komut yorumlayıcı** (`AiParser.kt`) — Türkçe/İngilizce komutunuzu bir
   düzenleme planına çevirir. Ağ gerekmez, anahtar gerekmez.
2. **Çevrimdışı video analizi** — Zaman çizelgesi boyunca kareler örneklenir
   (motorun `still()` köprüsüyle), parlaklık istatistikleri telefon üzerinde hesaplanır,
   öneriler üretilir.

İsteğe bağlı üçüncü katman olan çevrimiçi görme modeli **yalnızca siz kendi anahtarınızla
bağlarsanız** çalışır (BYOK, aşağıda).

## Plan → onay → uygula

Asistan hiçbir zaman videoyu kendiliğinden değiştirmez:

1. Komutunuz `AiStep` listesinden oluşan bir **plana** dönüşür (panelde adım adım görünür).
2. Her adımı ayrı ayrı ya da **Tümünü uygula** ile çalıştırabilirsiniz.
3. Her adım, editörün diğer araçlarının da kullandığı olağan motor komutudur
   (`EditorViewModel.edit/patch/command`, `removePauses`, `setCanvas`, `addText`…).
   Dolayısıyla her AI düzenlemesi **geri al** ile geri alınabilir ve proje dosyasında
   diğer düzenlemelerden ayırt edilemez.

Desteklenen adım türleri (`AiKind`): sessizlik kesme, yazı ekleme, panel açma
(altıyazı/çıkartma/efekt/filtre/ses/dışa aktar), en-boy oranı, hız, ses düzeyi,
ayna/döndür/ters/dondur, böl, sil, baştan/sondan kırpma, aralık kesme, otomatik
ışık-renk düzeltme, gürültü azaltma, ses netleştirme, geri al/yinele.

## BYOK: kendi görme modelinizi bağlama

Kutusunda "Çevrimiçi AI (BYOK)" bölümünü açın:

- **Uç adres**: OpenAI uyumlu bir taban adres (örn. `https://api.openai.com/v1`).
  Uygulama `/chat/completions` ekler; adres zaten onunla bitiyorsa olduğu gibi kullanılır.
- **Model**: Görme yeteneği olan bir model adı (örn. `gpt-4o-mini`).
  OpenRouter gibi uyumlu servisler de çalışır.
- **API anahtarı**: Kendi anahtarınız. Yalnızca bu telefonda, uygulamanın özel
  `oxygenedit-ai` tercihlerine yazılır; bizde sunucu olmadığı için bize hiç gitmez.

**AI ile gör** düğmesine dokunduğunuzda zaman çizelgesinden en fazla 6 kare (512px JPEG) +
zaman çizelgesi özeti seçtiğiniz adrese gönderilir ve modelden aynı `AiStep` listesinden
oluşan bir JSON planı istenir. Modelin cevabı allowlist'ten (`AiKind` sözlüğü) geçirilir;
bilinmeyen türler atılır. Model kareleri **doğrudan değiştiremez** — yalnızca plan önerir,
son karar ve uygulama sizindir.

İpucu: Yerel ağınızdaki OpenAI-uyumlu bir sunucuyu (örn. evdeki makinenizde LM Studio /
Ollama'nın uyumluluk modu) uç adres olarak verirseniz kareler telefonunuzdan çıkmadan
kendi donanımınızda işlenir.

## Gizlilik özeti

| Ne | Nereye gider? |
|---|---|
| Komut yorumlama, kare analizi, tüm düzenlemeler | Yalnızca telefonunuz |
| API anahtarınız | Yalnızca telefonunuz (uygulama özel alanı) |
| Kareler + özet | **Yalnızca** siz BYOK'u kurup **AI ile gör**'e dokunursanız, seçtiğiniz adrese |
| Hesap / oturum / telemetri | Yok |

## OpenCode ve diğer AI geliştirme araçlarıyla çalışmak

Depo, AI kodlama ajanlarıyla (örn. [OpenCode](https://opencode.ai)) çalışmaya hazırdır:
kökteki [AGENTS.md](../AGENTS.md), mimariyi, değiştirilmemesi gereken iç kimlikleri
(`capcraft.*` efekt id'leri, proje içi `capcraft…` anahtarları) ve build/test komutlarını
özetler. Tipik akış:

```bash
git clone https://github.com/OxygenForge-code/oxygenedit.git
cd oxygenedit
opencode   # AGENTS.md otomatik bağlam olarak okunur
```

Katkı kuralları üst metinde: plan adımları yalnızca var olan eylemler sözlüğünden seçilebilir,
yeni komut dili icat edilmez; yorumlayıcıya yeni bir amaç eklerken `AiParserTest`'e test yazılır.

## Yol haritası fikirleri

- Kanıt işlemi (transkript) farkında düzenlemeler: "şu kelimeyi dediğim yerleri kes"
  (mevcut `removePauses`/`cutRange` altyapısı hazır).
- Telefon üzerinde çalışan küçük bir görme modelinin opsiyonel indirmesi (mevcut
  model-indirme deseniyle, `concat-vision` üzerinden).
- Önerilen planların adım adım önizlemesi (uygulamadan önce zamanı atlama).

---

## English summary

OxygenEdit's AI assistant has **no sign-in and no server**. (1) An offline Turkish/English
parser (`AiParser.kt`) turns commands into a plan of undoable engine steps you approve.
(2) Offline analysis samples frames across the timeline on the phone and suggests fixes.
(3) Optionally, BYOK: connect any OpenAI-compatible vision endpoint with your own key
(stored only on your phone); frames are sent only when you tap the button, and the model
may only propose plan steps from a fixed whitelist — you apply them.
