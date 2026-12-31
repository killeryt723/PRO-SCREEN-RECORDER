package com.proscreenrecorder.ui

/** [hinglish] is Hindi written in English letters; it also picks the Hindi-style "what's new". */
enum class Language(val code: String, val label: String, val hinglish: Boolean = false) {
    ENGLISH("en", "English"),
    HINGLISH("hing", "Hinglish (Hindi in English letters)", true),
    HINDI("hi", "हिन्दी (Hindi)", true),
    BENGALI("bn", "বাংলা (Bengali)"),
    MARATHI("mr", "मराठी (Marathi)"),
    GUJARATI("gu", "ગુજરાતી (Gujarati)"),
    PUNJABI("pa", "ਪੰਜਾਬੀ (Punjabi)"),
    TAMIL("ta", "தமிழ் (Tamil)"),
    TELUGU("te", "తెలుగు (Telugu)"),
    KANNADA("kn", "ಕನ್ನಡ (Kannada)"),
    MALAYALAM("ml", "മലയാളം (Malayalam)"),
    URDU("ur", "اردو (Urdu)"),
    NEPALI("ne", "नेपाली (Nepali)"),
    SPANISH("es", "Español"),
    PORTUGUESE("pt", "Português"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
    RUSSIAN("ru", "Русский"),
    INDONESIAN("id", "Bahasa Indonesia"),
    TURKISH("tr", "Türkçe"),
    ARABIC("ar", "العربية"),
    CHINESE("zh", "中文"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
}

/**
 * Hinglish and Hindi cover the whole app. The other languages cover the main buttons and
 * headings; anything without a translation is shown in English.
 */
object Translations {
    /** The order of the words in every [short] row. */
    val core = (
        "Home|Videos|Record|Tools|Settings|Language|Your name|Continue|Skip|Welcome|SCREEN RECORD|AUDIO SOURCE|" +
            "MY VIDEOS|MY DEVICE|Processor|Display|START RECORDING|Pause|Resume|Stop & save|Cancel|Record now|" +
            "Ready to record|Paused|Play|Share|Delete|Rename|Save|Save in App|Unsave|Capture mode|Video quality|" +
            "Audio|Appearance|Storage|About|New version|Update now|Update later|New update available|Full screen|" +
            "Resolution|Frame rate|OK|Back|Model"
        ).split('|')

    val short: Map<Language, String> = mapOf(
        Language.BENGALI to "হোম|ভিডিও|রেকর্ড|টুলস|সেটিংস|ভাষা|আপনার নাম|চালিয়ে যান|এড়িয়ে যান|স্বাগতম|স্ক্রিন রেকর্ড|অডিও উৎস|আমার ভিডিও|আমার ডিভাইস|প্রসেসর|ডিসপ্লে|রেকর্ডিং শুরু|বিরতি|আবার শুরু|থামান ও সেভ|বাতিল|এখনই রেকর্ড|রেকর্ডের জন্য প্রস্তুত|বিরতিতে|চালান|শেয়ার|মুছুন|নাম বদলান|সেভ|অ্যাপে সেভ|আনসেভ|ক্যাপচার মোড|ভিডিওর মান|অডিও|চেহারা|স্টোরেজ|সম্পর্কে|নতুন সংস্করণ|এখনই আপডেট|পরে আপডেট|নতুন আপডেট এসেছে|পূর্ণ স্ক্রিন|রেজোলিউশন|ফ্রেম রেট|ঠিক আছে|পিছনে|মডেল",
        Language.MARATHI to "होम|व्हिडिओ|रेकॉर्ड|साधने|सेटिंग्ज|भाषा|तुमचे नाव|पुढे चला|वगळा|स्वागत|स्क्रीन रेकॉर्ड|ऑडिओ स्रोत|माझे व्हिडिओ|माझे डिव्हाइस|प्रोसेसर|डिस्प्ले|रेकॉर्डिंग सुरू करा|थांबवा|पुन्हा सुरू|बंद करा व सेव्ह|रद्द करा|आता रेकॉर्ड करा|रेकॉर्डसाठी तयार|थांबलेले|चालवा|शेअर|हटवा|नाव बदला|सेव्ह|अ‍ॅपमध्ये सेव्ह|अनसेव्ह|कॅप्चर मोड|व्हिडिओ गुणवत्ता|ऑडिओ|रूप|स्टोरेज|माहिती|नवीन आवृत्ती|आता अपडेट करा|नंतर अपडेट|नवीन अपडेट आले आहे|पूर्ण स्क्रीन|रिझोल्यूशन|फ्रेम रेट|ठीक आहे|मागे|मॉडेल",
        Language.GUJARATI to "હોમ|વિડિઓ|રેકોર્ડ|ટૂલ્સ|સેટિંગ્સ|ભાષા|તમારું નામ|આગળ વધો|છોડો|સ્વાગત|સ્ક્રીન રેકોર્ડ|ઑડિયો સ્ત્રોત|મારા વિડિઓ|મારું ડિવાઇસ|પ્રોસેસર|ડિસ્પ્લે|રેકોર્ડિંગ શરૂ કરો|થોભો|ફરી શરૂ|બંધ કરી સેવ|રદ કરો|હમણાં રેકોર્ડ કરો|રેકોર્ડ માટે તૈયાર|થોભેલું|ચલાવો|શેર|કાઢી નાખો|નામ બદલો|સેવ|ઍપમાં સેવ|અનસેવ|કૅપ્ચર મોડ|વિડિઓ ગુણવત્તા|ઑડિયો|દેખાવ|સ્ટોરેજ|વિશે|નવું વર્ઝન|હમણાં અપડેટ|પછી અપડેટ|નવું અપડેટ આવ્યું છે|પૂર્ણ સ્ક્રીન|રિઝોલ્યુશન|ફ્રેમ રેટ|બરાબર|પાછા|મોડેલ",
        Language.PUNJABI to "ਹੋਮ|ਵੀਡੀਓ|ਰਿਕਾਰਡ|ਟੂਲ|ਸੈਟਿੰਗਾਂ|ਭਾਸ਼ਾ|ਤੁਹਾਡਾ ਨਾਮ|ਜਾਰੀ ਰੱਖੋ|ਛੱਡੋ|ਜੀ ਆਇਆਂ ਨੂੰ|ਸਕ੍ਰੀਨ ਰਿਕਾਰਡ|ਆਡੀਓ ਸਰੋਤ|ਮੇਰੇ ਵੀਡੀਓ|ਮੇਰਾ ਡਿਵਾਈਸ|ਪ੍ਰੋਸੈਸਰ|ਡਿਸਪਲੇ|ਰਿਕਾਰਡਿੰਗ ਸ਼ੁਰੂ ਕਰੋ|ਰੋਕੋ|ਮੁੜ ਚਲਾਓ|ਬੰਦ ਕਰੋ ਤੇ ਸੇਵ|ਰੱਦ ਕਰੋ|ਹੁਣੇ ਰਿਕਾਰਡ ਕਰੋ|ਰਿਕਾਰਡ ਲਈ ਤਿਆਰ|ਰੁਕਿਆ ਹੋਇਆ|ਚਲਾਓ|ਸਾਂਝਾ ਕਰੋ|ਮਿਟਾਓ|ਨਾਮ ਬਦਲੋ|ਸੇਵ|ਐਪ ਵਿੱਚ ਸੇਵ|ਅਣਸੇਵ|ਕੈਪਚਰ ਮੋਡ|ਵੀਡੀਓ ਗੁਣਵੱਤਾ|ਆਡੀਓ|ਦਿੱਖ|ਸਟੋਰੇਜ|ਇਸ ਬਾਰੇ|ਨਵਾਂ ਵਰਜਨ|ਹੁਣੇ ਅੱਪਡੇਟ|ਬਾਅਦ ਵਿੱਚ ਅੱਪਡੇਟ|ਨਵਾਂ ਅੱਪਡੇਟ ਆਇਆ ਹੈ|ਪੂਰੀ ਸਕ੍ਰੀਨ|ਰੈਜ਼ੋਲਿਊਸ਼ਨ|ਫ੍ਰੇਮ ਰੇਟ|ਠੀਕ ਹੈ|ਪਿੱਛੇ|ਮਾਡਲ",
        Language.TAMIL to "முகப்பு|வீடியோக்கள்|பதிவு|கருவிகள்|அமைப்புகள்|மொழி|உங்கள் பெயர்|தொடரவும்|தவிர்|வரவேற்கிறோம்|திரைப் பதிவு|ஆடியோ மூலம்|என் வீடியோக்கள்|என் சாதனம்|செயலி|திரை|பதிவைத் தொடங்கு|இடைநிறுத்து|தொடர்|நிறுத்தி சேமி|ரத்து|இப்போதே பதிவு|பதிவுக்குத் தயார்|இடைநிறுத்தம்|இயக்கு|பகிர்|நீக்கு|பெயர் மாற்று|சேமி|ஆப்பில் சேமி|சேமிப்பை நீக்கு|பதிவு முறை|வீடியோ தரம்|ஆடியோ|தோற்றம்|சேமிப்பகம்|பற்றி|புதிய பதிப்பு|இப்போது புதுப்பி|பிறகு புதுப்பி|புதிய புதுப்பிப்பு வந்துள்ளது|முழுத் திரை|தெளிவுத்திறன்|பிரேம் வீதம்|சரி|பின்|மாடல்",
        Language.TELUGU to "హోమ్|వీడియోలు|రికార్డ్|టూల్స్|సెట్టింగ్‌లు|భాష|మీ పేరు|కొనసాగించు|దాటవేయి|స్వాగతం|స్క్రీన్ రికార్డ్|ఆడియో మూలం|నా వీడియోలు|నా పరికరం|ప్రాసెసర్|డిస్‌ప్లే|రికార్డింగ్ ప్రారంభించు|పాజ్|కొనసాగించు|ఆపి సేవ్ చేయి|రద్దు|ఇప్పుడే రికార్డ్ చేయి|రికార్డ్‌కు సిద్ధం|పాజ్ అయింది|ప్లే|షేర్|తొలగించు|పేరు మార్చు|సేవ్|యాప్‌లో సేవ్|అన్‌సేవ్|క్యాప్చర్ మోడ్|వీడియో నాణ్యత|ఆడియో|రూపం|స్టోరేజ్|గురించి|కొత్త వెర్షన్|ఇప్పుడే అప్‌డేట్|తర్వాత అప్‌డేట్|కొత్త అప్‌డేట్ వచ్చింది|పూర్తి స్క్రీన్|రిజల్యూషన్|ఫ్రేమ్ రేట్|సరే|వెనుకకు|మోడల్",
        Language.KANNADA to "ಮುಖಪುಟ|ವೀಡಿಯೊಗಳು|ರೆಕಾರ್ಡ್|ಪರಿಕರಗಳು|ಸೆಟ್ಟಿಂಗ್‌ಗಳು|ಭಾಷೆ|ನಿಮ್ಮ ಹೆಸರು|ಮುಂದುವರಿಸಿ|ಬಿಟ್ಟುಬಿಡಿ|ಸ್ವಾಗತ|ಸ್ಕ್ರೀನ್ ರೆಕಾರ್ಡ್|ಆಡಿಯೊ ಮೂಲ|ನನ್ನ ವೀಡಿಯೊಗಳು|ನನ್ನ ಸಾಧನ|ಪ್ರೊಸೆಸರ್|ಡಿಸ್‌ಪ್ಲೇ|ರೆಕಾರ್ಡಿಂಗ್ ಪ್ರಾರಂಭಿಸಿ|ವಿರಾಮ|ಮುಂದುವರಿಸಿ|ನಿಲ್ಲಿಸಿ ಉಳಿಸಿ|ರದ್ದು|ಈಗಲೇ ರೆಕಾರ್ಡ್ ಮಾಡಿ|ರೆಕಾರ್ಡ್‌ಗೆ ಸಿದ್ಧ|ವಿರಾಮದಲ್ಲಿದೆ|ಪ್ಲೇ|ಹಂಚಿಕೊಳ್ಳಿ|ಅಳಿಸಿ|ಹೆಸರು ಬದಲಿಸಿ|ಉಳಿಸಿ|ಆ್ಯಪ್‌ನಲ್ಲಿ ಉಳಿಸಿ|ಅನ್‌ಸೇವ್|ಕ್ಯಾಪ್ಚರ್ ಮೋಡ್|ವೀಡಿಯೊ ಗುಣಮಟ್ಟ|ಆಡಿಯೊ|ರೂಪ|ಸಂಗ್ರಹಣೆ|ಕುರಿತು|ಹೊಸ ಆವೃತ್ತಿ|ಈಗ ಅಪ್‌ಡೇಟ್|ನಂತರ ಅಪ್‌ಡೇಟ್|ಹೊಸ ಅಪ್‌ಡೇಟ್ ಬಂದಿದೆ|ಪೂರ್ಣ ಪರದೆ|ರೆಸಲ್ಯೂಶನ್|ಫ್ರೇಮ್ ದರ|ಸರಿ|ಹಿಂದೆ|ಮಾದರಿ",
        Language.MALAYALAM to "ഹോം|വീഡിയോകൾ|റെക്കോർഡ്|ടൂളുകൾ|ക്രമീകരണം|ഭാഷ|നിങ്ങളുടെ പേര്|തുടരുക|ഒഴിവാക്കുക|സ്വാഗതം|സ്ക്രീൻ റെക്കോർഡ്|ഓഡിയോ ഉറവിടം|എന്റെ വീഡിയോകൾ|എന്റെ ഉപകരണം|പ്രോസസർ|ഡിസ്പ്ലേ|റെക്കോർഡിംഗ് തുടങ്ങുക|താൽക്കാലികമായി നിർത്തുക|പുനരാരംഭിക്കുക|നിർത്തി സേവ് ചെയ്യുക|റദ്ദാക്കുക|ഇപ്പോൾ റെക്കോർഡ് ചെയ്യുക|റെക്കോർഡിന് തയ്യാർ|നിർത്തിവെച്ചു|പ്ലേ|പങ്കിടുക|ഇല്ലാതാക്കുക|പേര് മാറ്റുക|സേവ്|ആപ്പിൽ സേവ്|അൺസേവ്|ക്യാപ്ചർ മോഡ്|വീഡിയോ നിലവാരം|ഓഡിയോ|രൂപം|സ്റ്റോറേജ്|വിവരം|പുതിയ പതിപ്പ്|ഇപ്പോൾ അപ്ഡേറ്റ്|പിന്നീട് അപ്ഡേറ്റ്|പുതിയ അപ്ഡേറ്റ് വന്നു|മുഴുവൻ സ്ക്രീൻ|റെസല്യൂഷൻ|ഫ്രെയിം റേറ്റ്|ശരി|പിന്നോട്ട്|മോഡൽ",
        Language.URDU to "ہوم|ویڈیوز|ریکارڈ|ٹولز|ترتیبات|زبان|آپ کا نام|جاری رکھیں|چھوڑیں|خوش آمدید|اسکرین ریکارڈ|آڈیو ذریعہ|میری ویڈیوز|میرا آلہ|پروسیسر|ڈسپلے|ریکارڈنگ شروع کریں|روکیں|دوبارہ چلائیں|بند کر کے محفوظ کریں|منسوخ|ابھی ریکارڈ کریں|ریکارڈ کے لیے تیار|رکا ہوا|چلائیں|شیئر|حذف کریں|نام بدلیں|محفوظ کریں|ایپ میں محفوظ|غیر محفوظ کریں|کیپچر موڈ|ویڈیو معیار|آڈیو|ظاہری شکل|اسٹوریج|تعارف|نیا ورژن|ابھی اپڈیٹ|بعد میں اپڈیٹ|نئی اپڈیٹ آ گئی ہے|پوری اسکرین|ریزولوشن|فریم ریٹ|ٹھیک ہے|واپس|ماڈل",
        Language.NEPALI to "गृह|भिडियो|रेकर्ड|औजार|सेटिङ|भाषा|तपाईंको नाम|जारी राख्नुहोस्|छोड्नुहोस्|स्वागत|स्क्रिन रेकर्ड|अडियो स्रोत|मेरा भिडियो|मेरो उपकरण|प्रोसेसर|डिस्प्ले|रेकर्डिङ सुरु गर्नुहोस्|रोक्नुहोस्|फेरि सुरु|बन्द गरी सेभ|रद्द|अहिले रेकर्ड गर्नुहोस्|रेकर्डका लागि तयार|रोकिएको|चलाउनुहोस्|सेयर|मेटाउनुहोस्|नाम बदल्नुहोस्|सेभ|एपमा सेभ|अनसेभ|क्याप्चर मोड|भिडियो गुणस्तर|अडियो|रूप|भण्डारण|बारेमा|नयाँ संस्करण|अहिले अपडेट|पछि अपडेट|नयाँ अपडेट आयो|पूरा स्क्रिन|रिजोल्युसन|फ्रेम दर|ठीक छ|पछाडि|मोडेल",
        Language.SPANISH to "Inicio|Vídeos|Grabar|Herramientas|Ajustes|Idioma|Tu nombre|Continuar|Omitir|Bienvenido|GRABAR PANTALLA|FUENTE DE AUDIO|MIS VÍDEOS|MI DISPOSITIVO|Procesador|Pantalla|EMPEZAR A GRABAR|Pausar|Reanudar|Parar y guardar|Cancelar|Grabar ahora|Listo para grabar|En pausa|Reproducir|Compartir|Eliminar|Renombrar|Guardar|Guardar en la app|Sacar de la app|Modo de captura|Calidad de vídeo|Audio|Apariencia|Almacenamiento|Acerca de|Nueva versión|Actualizar ahora|Actualizar luego|Hay una actualización|Pantalla completa|Resolución|Fotogramas|Aceptar|Atrás|Modelo",
        Language.PORTUGUESE to "Início|Vídeos|Gravar|Ferramentas|Configurações|Idioma|Seu nome|Continuar|Pular|Bem-vindo|GRAVAR TELA|FONTE DE ÁUDIO|MEUS VÍDEOS|MEU APARELHO|Processador|Tela|INICIAR GRAVAÇÃO|Pausar|Retomar|Parar e salvar|Cancelar|Gravar agora|Pronto para gravar|Pausado|Reproduzir|Compartilhar|Excluir|Renomear|Salvar|Salvar no app|Tirar do app|Modo de captura|Qualidade do vídeo|Áudio|Aparência|Armazenamento|Sobre|Nova versão|Atualizar agora|Atualizar depois|Nova atualização disponível|Tela inteira|Resolução|Taxa de quadros|OK|Voltar|Modelo",
        Language.FRENCH to "Accueil|Vidéos|Enregistrer|Outils|Réglages|Langue|Votre nom|Continuer|Passer|Bienvenue|ENREGISTRER L'ÉCRAN|SOURCE AUDIO|MES VIDÉOS|MON APPAREIL|Processeur|Écran|DÉMARRER|Pause|Reprendre|Arrêter et sauver|Annuler|Enregistrer maintenant|Prêt à enregistrer|En pause|Lire|Partager|Supprimer|Renommer|Sauver|Garder dans l'appli|Retirer de l'appli|Mode de capture|Qualité vidéo|Audio|Apparence|Stockage|À propos|Nouvelle version|Mettre à jour|Plus tard|Mise à jour disponible|Plein écran|Résolution|Images par seconde|OK|Retour|Modèle",
        Language.GERMAN to "Start|Videos|Aufnehmen|Werkzeuge|Einstellungen|Sprache|Dein Name|Weiter|Überspringen|Willkommen|BILDSCHIRMAUFNAHME|AUDIOQUELLE|MEINE VIDEOS|MEIN GERÄT|Prozessor|Anzeige|AUFNAHME STARTEN|Pause|Fortsetzen|Stopp und speichern|Abbrechen|Jetzt aufnehmen|Bereit zur Aufnahme|Pausiert|Abspielen|Teilen|Löschen|Umbenennen|Speichern|In App speichern|Aus App holen|Aufnahmemodus|Videoqualität|Audio|Darstellung|Speicher|Über|Neue Version|Jetzt aktualisieren|Später aktualisieren|Neues Update verfügbar|Vollbild|Auflösung|Bildrate|OK|Zurück|Modell",
        Language.RUSSIAN to "Главная|Видео|Запись|Инструменты|Настройки|Язык|Ваше имя|Продолжить|Пропустить|Добро пожаловать|ЗАПИСЬ ЭКРАНА|ИСТОЧНИК ЗВУКА|МОИ ВИДЕО|МОЁ УСТРОЙСТВО|Процессор|Экран|НАЧАТЬ ЗАПИСЬ|Пауза|Продолжить|Стоп и сохранить|Отмена|Записать сейчас|Готово к записи|На паузе|Смотреть|Поделиться|Удалить|Переименовать|Сохранить|Сохранить в приложении|Вернуть в галерею|Режим захвата|Качество видео|Звук|Оформление|Память|О приложении|Новая версия|Обновить сейчас|Обновить позже|Доступно обновление|Весь экран|Разрешение|Частота кадров|ОК|Назад|Модель",
        Language.INDONESIAN to "Beranda|Video|Rekam|Alat|Setelan|Bahasa|Nama Anda|Lanjutkan|Lewati|Selamat datang|REKAM LAYAR|SUMBER AUDIO|VIDEO SAYA|PERANGKAT SAYA|Prosesor|Layar|MULAI MEREKAM|Jeda|Lanjutkan|Berhenti & simpan|Batal|Rekam sekarang|Siap merekam|Dijeda|Putar|Bagikan|Hapus|Ganti nama|Simpan|Simpan di Aplikasi|Batal simpan|Mode tangkapan|Kualitas video|Audio|Tampilan|Penyimpanan|Tentang|Versi baru|Perbarui sekarang|Perbarui nanti|Ada pembaruan baru|Layar penuh|Resolusi|Kecepatan bingkai|OK|Kembali|Model",
        Language.TURKISH to "Ana sayfa|Videolar|Kaydet|Araçlar|Ayarlar|Dil|Adınız|Devam|Atla|Hoş geldiniz|EKRAN KAYDI|SES KAYNAĞI|VİDEOLARIM|CİHAZIM|İşlemci|Ekran|KAYDI BAŞLAT|Duraklat|Sürdür|Durdur ve kaydet|İptal|Şimdi kaydet|Kayda hazır|Duraklatıldı|Oynat|Paylaş|Sil|Yeniden adlandır|Kaydet|Uygulamaya kaydet|Uygulamadan çıkar|Yakalama modu|Video kalitesi|Ses|Görünüm|Depolama|Hakkında|Yeni sürüm|Şimdi güncelle|Sonra güncelle|Yeni güncelleme var|Tam ekran|Çözünürlük|Kare hızı|Tamam|Geri|Model",
        Language.ARABIC to "الرئيسية|الفيديوهات|تسجيل|الأدوات|الإعدادات|اللغة|اسمك|متابعة|تخطي|مرحبًا|تسجيل الشاشة|مصدر الصوت|فيديوهاتي|جهازي|المعالج|الشاشة|بدء التسجيل|إيقاف مؤقت|استئناف|إيقاف وحفظ|إلغاء|سجّل الآن|جاهز للتسجيل|متوقف مؤقتًا|تشغيل|مشاركة|حذف|إعادة تسمية|حفظ|حفظ في التطبيق|إلغاء الحفظ|وضع الالتقاط|جودة الفيديو|الصوت|المظهر|التخزين|حول|إصدار جديد|حدّث الآن|حدّث لاحقًا|يوجد تحديث جديد|ملء الشاشة|الدقة|معدل الإطارات|موافق|رجوع|الطراز",
        Language.CHINESE to "首页|视频|录制|工具|设置|语言|你的名字|继续|跳过|欢迎|屏幕录制|音频来源|我的视频|我的设备|处理器|屏幕|开始录制|暂停|继续录制|停止并保存|取消|立即录制|准备录制|已暂停|播放|分享|删除|重命名|保存|保存到应用|取消保存|捕获模式|视频质量|音频|外观|存储|关于|新版本|立即更新|稍后更新|有新的更新|全屏|分辨率|帧率|确定|返回|型号",
        Language.JAPANESE to "ホーム|動画|録画|ツール|設定|言語|お名前|次へ|スキップ|ようこそ|画面録画|音声ソース|マイ動画|マイ端末|プロセッサ|画面|録画を開始|一時停止|再開|停止して保存|キャンセル|今すぐ録画|録画できます|一時停止中|再生|共有|削除|名前を変更|保存|アプリに保存|保存を解除|キャプチャ方式|画質|音声|外観|ストレージ|情報|新しいバージョン|今すぐ更新|後で更新|新しい更新があります|全画面|解像度|フレームレート|OK|戻る|モデル",
        Language.KOREAN to "홈|동영상|녹화|도구|설정|언어|이름|계속|건너뛰기|환영합니다|화면 녹화|오디오 소스|내 동영상|내 기기|프로세서|화면|녹화 시작|일시정지|다시 시작|중지하고 저장|취소|지금 녹화|녹화 준비 완료|일시정지됨|재생|공유|삭제|이름 변경|저장|앱에 저장|저장 해제|캡처 모드|동영상 화질|오디오|화면 스타일|저장공간|정보|새 버전|지금 업데이트|나중에 업데이트|새 업데이트가 있습니다|전체 화면|해상도|프레임 속도|확인|뒤로|모델",
    )

    private val tables = HashMap<Language, Map<String, String>>()

    fun of(language: Language): Map<String, String> = synchronized(tables) {
        tables.getOrPut(language) {
            when (language) {
                Language.ENGLISH -> emptyMap()
                Language.HINGLISH -> full.associate { it[0] to it[1] }
                Language.HINDI -> full.associate { it[0] to it[2] }
                else -> core.zip(short.getValue(language).split('|')).toMap()
            }
        }
    }

    /** Every text the app can show, in English. */
    val keys: List<String> get() = full.map { it[0] }

    /** English, Hinglish, Hindi. */
    private val full: List<Array<String>> by lazy { FullText.rows }
}

/** Puts [args] into the %s places of [template] in order. Other % signs stay as they are. */
fun fill(template: String, args: Array<out Any?>): String {
    if (args.isEmpty()) return template
    val parts = template.split("%s")
    return buildString {
        parts.forEachIndexed { i, part ->
            append(part)
            if (i < parts.lastIndex) append(args.getOrNull(i)?.toString() ?: "%s")
        }
    }
}
