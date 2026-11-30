import 'dart:math' as math;

import 'package:adhan/adhan.dart';
import 'package:flutter/material.dart';
import 'package:flutter_compass/flutter_compass.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:geolocator/geolocator.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:timezone/data/latest.dart' as tzdata;
import 'package:timezone/timezone.dart' as tz;

final notifications = FlutterLocalNotificationsPlugin();
const prayerNames = ['الفجر', 'الظهر', 'العصر', 'المغرب', 'العشاء'];
const green = Color(0xFF1B7F5C);

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  tzdata.initializeTimeZones();
  tz.setLocalLocation(tz.getLocation('Asia/Baghdad'));
  await notifications.initialize(const InitializationSettings(
    android: AndroidInitializationSettings('@mipmap/ic_launcher'),
  ));
  final android = notifications.resolvePlatformSpecificImplementation<
      AndroidFlutterLocalNotificationsPlugin>();
  await android?.requestNotificationsPermission();
  await android?.requestExactAlarmsPermission();
  runApp(const App());
}

// ================= الموقع والمواقيت =================

Future<Coordinates> loadCoords() async {
  final p = await SharedPreferences.getInstance();
  return Coordinates(p.getDouble('lat') ?? 33.3152, p.getDouble('lng') ?? 44.3661);
}

Future<Coordinates?> detectLocation() async {
  var perm = await Geolocator.checkPermission();
  if (perm == LocationPermission.denied) {
    perm = await Geolocator.requestPermission();
  }
  if (perm == LocationPermission.denied ||
      perm == LocationPermission.deniedForever) {
    return null;
  }
  final pos = await Geolocator.getCurrentPosition();
  final p = await SharedPreferences.getInstance();
  await p.setDouble('lat', pos.latitude);
  await p.setDouble('lng', pos.longitude);
  return Coordinates(pos.latitude, pos.longitude);
}

List<DateTime> timesFor(Coordinates c, DateTime d) {
  final params = CalculationMethod.muslim_world_league.getParameters();
  params.madhab = Madhab.shafi;
  final t = PrayerTimes(c, DateComponents.from(d), params);
  return [t.fajr, t.dhuhr, t.asr, t.maghrib, t.isha]
      .map((e) => e.toLocal())
      .toList();
}

// ================= التنبيهات =================

NotificationDetails _details(String channel) => NotificationDetails(
      android: AndroidNotificationDetails(
        channel,
        channel == 'adhan' ? 'وقت الصلاة' : 'تنبيه الوضوء',
        importance: Importance.max,
        priority: Priority.high,
        playSound: true,
      ),
    );

Future<void> _schedule(
    int id, String title, String body, DateTime when, String channel) {
  return notifications.zonedSchedule(
    id,
    title,
    body,
    tz.TZDateTime.from(when, tz.local),
    _details(channel),
    androidScheduleMode: AndroidScheduleMode.exactAllowWhileIdle,
    uiLocalNotificationDateInterpretation:
        UILocalNotificationDateInterpretation.absoluteTime,
  );
}

Future<void> scheduleAll(Coordinates c) async {
  await notifications.cancelAll();
  final now = DateTime.now();
  var id = 0;
  for (var day = 0; day < 7; day++) {
    final times = timesFor(c, now.add(Duration(days: day)));
    for (var i = 0; i < 5; i++) {
      final t = times[i];
      final wudu = t.subtract(const Duration(minutes: 5));
      if (wudu.isAfter(now)) {
        await _schedule(id++, 'تهيّأ للصلاة 🤍',
            'باقي ٥ دقايق على صلاة ${prayerNames[i]} — توضّأ', wudu, 'wudu');
      }
      if (t.isAfter(now)) {
        await _schedule(id++, 'حان وقت صلاة ${prayerNames[i]}',
            'حيّ على الصلاة، حيّ على الفلاح', t, 'adhan');
      }
    }
  }
}

// ================= البيانات =================

const tips = [
  'ابدأ يومك بأذكار الصباح، وخلّها عادة ثابتة.',
  'صلّ الصلاة بأول وقتها، هذا من أحب الأعمال إلى الله.',
  'الابتسامة بوجه أخوك صدقة.',
  'اقرأ ولو صفحة واحدة من القرآن كل يوم، القليل الدايم خير من الكثير المنقطع.',
  'لا تنسى الدعاء لوالديك.',
  'الاستغفار يفتح أبواب الرزق والفرج، أكثر منه.',
  'حافظ على سنن الرواتب، فهي تجبر النقص في الفرائض.',
  'الصدقة ولو بالقليل، لا تحتقر شي من المعروف.',
  'قبل ما تنام، اقرأ آية الكرسي وأذكار النوم.',
  'صلّ على النبي ﷺ، خصوصاً يوم الجمعة.',
  'اجلس بعد الصلاة دقيقة تسبّح وتحمد وتكبّر.',
  'الكلمة الطيبة صدقة، فاختر كلامك.',
];

const duas = [
  ['عند الاستيقاظ', 'الحمد لله الذي أحيانا بعد ما أماتنا وإليه النشور'],
  ['بعد الوضوء', 'أشهد أن لا إله إلا الله وحده لا شريك له، وأشهد أن محمداً عبده ورسوله'],
  ['عند الخروج من البيت', 'بسم الله، توكلت على الله، ولا حول ولا قوة إلا بالله'],
  ['بعد الأذان', 'اللهم ربّ هذه الدعوة التامة والصلاة القائمة، آتِ محمداً الوسيلة والفضيلة، وابعثه مقاماً محموداً الذي وعدته'],
  ['قبل الطعام', 'بسم الله'],
  ['بعد الطعام', 'الحمد لله الذي أطعمني هذا ورزقنيه من غير حول مني ولا قوة'],
  ['عند الكرب', 'لا إله إلا أنت سبحانك إني كنت من الظالمين'],
  ['عند الهمّ والحزن', 'اللهم إني أعوذ بك من الهمّ والحزن، والعجز والكسل، والبخل والجبن، وضلع الدين وغلبة الرجال'],
  ['عند النوم', 'باسمك اللهم أموت وأحيا'],
  ['دعاء جامع', 'ربنا آتنا في الدنيا حسنة وفي الآخرة حسنة وقنا عذاب النار'],
];

// نموذج: أضف باقي السور بنفس الصيغة
const quran = [
  {
    'n': 1,
    'name': 'الفاتحة',
    'ayahs': [
      'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ',
      'ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ',
      'ٱلرَّحْمَٰنِ ٱلرَّحِيمِ',
      'مَٰلِكِ يَوْمِ ٱلدِّينِ',
      'إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ',
      'ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ',
      'صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ',
    ],
  },
  {
    'n': 112,
    'name': 'الإخلاص',
    'ayahs': [
      'قُلْ هُوَ ٱللَّهُ أَحَدٌ',
      'ٱللَّهُ ٱلصَّمَدُ',
      'لَمْ يَلِدْ وَلَمْ يُولَدْ',
      'وَلَمْ يَكُن لَّهُۥ كُفُوًا أَحَدٌۢ',
    ],
  },
];

const letters = [
  ['ا', 'ألف'], ['ب', 'باء'], ['ت', 'تاء'], ['ث', 'ثاء'], ['ج', 'جيم'],
  ['ح', 'حاء'], ['خ', 'خاء'], ['د', 'دال'], ['ذ', 'ذال'], ['ر', 'راء'],
  ['ز', 'زاي'], ['س', 'سين'], ['ش', 'شين'], ['ص', 'صاد'], ['ض', 'ضاد'],
  ['ط', 'طاء'], ['ظ', 'ظاء'], ['ع', 'عين'], ['غ', 'غين'], ['ف', 'فاء'],
  ['ق', 'قاف'], ['ك', 'كاف'], ['ل', 'لام'], ['م', 'ميم'], ['ن', 'نون'],
  ['ه', 'هاء'], ['و', 'واو'], ['ي', 'ياء'],
];

const harakat = [
  ['ـَ', 'الفتحة', 'بَ  ← تُنطق "با" قصيرة'],
  ['ـُ', 'الضمة', 'بُ  ← تُنطق "بو" قصيرة'],
  ['ـِ', 'الكسرة', 'بِ  ← تُنطق "بي" قصيرة'],
  ['ـْ', 'السكون', 'أَبْ  ← الحرف ساكن بدون حركة'],
  ['ـّ', 'الشدّة', 'رَبَّ  ← الحرف يُنطق مرتين'],
  ['ـً', 'تنوين الفتح', 'بًا  ← "بَن"'],
  ['ـٌ', 'تنوين الضم', 'بٌ  ← "بُن"'],
  ['ـٍ', 'تنوين الكسر', 'بٍ  ← "بِن"'],
];

const madood = [
  ['مدّ الألف', 'بَا  ← فتحة + ألف: نمدّ الصوت'],
  ['مدّ الواو', 'بُو  ← ضمة + واو ساكنة: نمدّ الصوت'],
  ['مدّ الياء', 'بِي  ← كسرة + ياء ساكنة: نمدّ الصوت'],
  ['نصيحة', 'اقرأ الفاتحة والإخلاص من تبويب القرآن وطبّق عليها ما تعلمت.'],
];

// ================= التطبيق =================

class App extends StatelessWidget {
  const App({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
        title: 'رفيق المسلم',
        debugShowCheckedModeBanner: false,
        theme: ThemeData(useMaterial3: true, colorSchemeSeed: green),
        builder: (c, child) =>
            Directionality(textDirection: TextDirection.rtl, child: child!),
        home: const Shell(),
      );
}

class Shell extends StatefulWidget {
  const Shell({super.key});
  @override
  State<Shell> createState() => _ShellState();
}

class _ShellState extends State<Shell> {
  int i = 0;
  final pages = const [
    HomePage(), QuranPage(), DuasPage(), LearnPage(), QiblaPage()
  ];
  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('رفيق المسلم'), centerTitle: true),
        body: pages[i],
        bottomNavigationBar: NavigationBar(
          selectedIndex: i,
          onDestinationSelected: (v) => setState(() => i = v),
          destinations: const [
            NavigationDestination(icon: Icon(Icons.access_time), label: 'الصلاة'),
            NavigationDestination(icon: Icon(Icons.menu_book), label: 'القرآن'),
            NavigationDestination(icon: Icon(Icons.favorite), label: 'الأدعية'),
            NavigationDestination(icon: Icon(Icons.school), label: 'تعلّم'),
            NavigationDestination(icon: Icon(Icons.explore), label: 'القبلة'),
          ],
        ),
      );
}

// ---------- الصلاة ----------

class HomePage extends StatefulWidget {
  const HomePage({super.key});
  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  List<DateTime> times = [];

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    final c = await loadCoords();
    await scheduleAll(c);
    if (mounted) setState(() => times = timesFor(c, DateTime.now()));
  }

  Future<void> _locate() async {
    try {
      final c = await detectLocation();
      if (c == null) {
        _snack('ما انعطت صلاحية الموقع');
        return;
      }
      await scheduleAll(c);
      setState(() => times = timesFor(c, DateTime.now()));
      _snack('انحدّث الموقع والمواقيت');
    } catch (_) {
      _snack('ما كدرنا نحدد الموقع، شغّل الـ GPS');
    }
  }

  void _snack(String s) =>
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(s)));

  int get nextIndex {
    final now = DateTime.now();
    for (var i = 0; i < times.length; i++) {
      if (times[i].isAfter(now)) return i;
    }
    return -1;
  }

  @override
  Widget build(BuildContext context) {
    final tip =
        tips[DateTime.now().difference(DateTime(2024)).inDays % tips.length];
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          color: Theme.of(context).colorScheme.primaryContainer,
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              const Text('نصيحة اليوم 🌙',
                  style: TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
              const SizedBox(height: 8),
              Text(tip, style: const TextStyle(fontSize: 17, height: 1.6)),
            ]),
          ),
        ),
        const SizedBox(height: 12),
        for (var i = 0; i < times.length; i++)
          Card(
            shape: i == nextIndex
                ? RoundedRectangleBorder(
                    side: const BorderSide(color: green, width: 2),
                    borderRadius: BorderRadius.circular(12))
                : null,
            child: ListTile(
              title: Text(prayerNames[i],
                  style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
              subtitle: i == nextIndex ? const Text('الصلاة الجاية') : null,
              trailing: Text(TimeOfDay.fromDateTime(times[i]).format(context),
                  style: const TextStyle(fontSize: 20)),
            ),
          ),
        const SizedBox(height: 8),
        FilledButton.icon(
            onPressed: _locate,
            icon: const Icon(Icons.my_location),
            label: const Text('حدّد موقعي (بدون نت)')),
        const SizedBox(height: 8),
        OutlinedButton.icon(
            onPressed: () => notifications.show(
                999, 'تجربة التنبيه', 'التنبيهات تشتغل تمام ✅', _details('adhan')),
            icon: const Icon(Icons.notifications_active),
            label: const Text('تجربة التنبيه')),
      ],
    );
  }
}

// ---------- القرآن ----------

class QuranPage extends StatelessWidget {
  const QuranPage({super.key});
  @override
  Widget build(BuildContext context) => ListView.separated(
        itemCount: quran.length,
        separatorBuilder: (_, __) => const Divider(height: 1),
        itemBuilder: (_, i) {
          final s = quran[i];
          return ListTile(
            leading: CircleAvatar(child: Text('${s['n']}')),
            title: Text('سورة ${s['name']}', style: const TextStyle(fontSize: 20)),
            subtitle: Text('${(s['ayahs'] as List).length} آيات'),
            onTap: () => Navigator.push(
                context, MaterialPageRoute(builder: (_) => SurahPage(s))),
          );
        },
      );
}

class SurahPage extends StatefulWidget {
  final Map s;
  const SurahPage(this.s, {super.key});
  @override
  State<SurahPage> createState() => _SurahPageState();
}

class _SurahPageState extends State<SurahPage> {
  double size = 28;
  @override
  Widget build(BuildContext context) {
    final ayahs = widget.s['ayahs'] as List;
    final text = StringBuffer();
    for (var i = 0; i < ayahs.length; i++) {
      text.write('${ayahs[i]} ﴿${i + 1}﴾ ');
    }
    return Scaffold(
      appBar: AppBar(title: Text('سورة ${widget.s['name']}'), actions: [
        IconButton(
            icon: const Icon(Icons.text_decrease),
            onPressed: () => setState(() => size = (size - 2).clamp(18, 48))),
        IconButton(
            icon: const Icon(Icons.text_increase),
            onPressed: () => setState(() => size = (size + 2).clamp(18, 48))),
      ]),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Text(text.toString(),
            textAlign: TextAlign.justify,
            style: TextStyle(fontSize: size, height: 2.2)),
      ),
    );
  }
}

// ---------- الأدعية ----------

class DuasPage extends StatelessWidget {
  const DuasPage({super.key});
  @override
  Widget build(BuildContext context) => ListView(
        padding: const EdgeInsets.all(12),
        children: [
          for (final d in duas)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(d[0],
                      style: const TextStyle(
                          fontWeight: FontWeight.bold, color: green)),
                  const SizedBox(height: 8),
                  Text(d[1], style: const TextStyle(fontSize: 20, height: 1.9)),
                ]),
              ),
            ),
        ],
      );
}

// ---------- تعلّم القراءة ----------

class LearnPage extends StatelessWidget {
  const LearnPage({super.key});

  void _letterDialog(BuildContext c, String l, String name) => showDialog(
        context: c,
        builder: (_) => AlertDialog(
          title: Text('حرف $name', textAlign: TextAlign.center),
          content: Column(mainAxisSize: MainAxisSize.min, children: [
            Text('$l  $l\u064E  $l\u064F  $l\u0650  $l\u0652',
                style: const TextStyle(fontSize: 36)),
            const SizedBox(height: 8),
            const Text('الحرف ثم: فتحة، ضمة، كسرة، سكون'),
          ]),
        ),
      );

  @override
  Widget build(BuildContext context) => DefaultTabController(
        length: 3,
        child: Column(children: [
          const TabBar(tabs: [
            Tab(text: 'الحروف'),
            Tab(text: 'الحركات'),
            Tab(text: 'المدود'),
          ]),
          Expanded(
            child: TabBarView(children: [
              GridView.count(
                crossAxisCount: 4,
                padding: const EdgeInsets.all(12),
                children: [
                  for (final l in letters)
                    InkWell(
                      onTap: () => _letterDialog(context, l[0], l[1]),
                      child: Card(
                        child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Text(l[0], style: const TextStyle(fontSize: 34)),
                              Text(l[1]),
                            ]),
                      ),
                    ),
                ],
              ),
              ListView(padding: const EdgeInsets.all(12), children: [
                for (final h in harakat)
                  Card(
                    child: ListTile(
                      leading: Text(h[0], style: const TextStyle(fontSize: 34)),
                      title: Text(h[1]),
                      subtitle: Text(h[2], style: const TextStyle(fontSize: 18)),
                    ),
                  ),
              ]),
              ListView(padding: const EdgeInsets.all(12), children: [
                for (final m in madood)
                  Card(
                    child: ListTile(
                      title: Text(m[0]),
                      subtitle: Text(m[1], style: const TextStyle(fontSize: 18)),
                    ),
                  ),
              ]),
            ]),
          ),
        ]),
      );
}

// ---------- القبلة ----------

class QiblaPage extends StatefulWidget {
  const QiblaPage({super.key});
  @override
  State<QiblaPage> createState() => _QiblaPageState();
}

class _QiblaPageState extends State<QiblaPage> {
  double? qibla;

  @override
  void initState() {
    super.initState();
    loadCoords().then((c) {
      if (mounted) setState(() => qibla = Qibla(c).direction);
    });
  }

  @override
  Widget build(BuildContext context) {
    if (qibla == null) return const Center(child: CircularProgressIndicator());
    return StreamBuilder<CompassEvent>(
      stream: FlutterCompass.events,
      builder: (context, snap) {
        final heading = snap.data?.heading;
        if (heading == null) {
          return const Center(child: Text('البوصلة غير متوفرة بهذا الجهاز'));
        }
        final angle = (qibla! - heading) * math.pi / 180;
        return Center(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            Transform.rotate(
              angle: angle,
              child: const Icon(Icons.navigation, size: 180, color: green),
            ),
            const SizedBox(height: 16),
            Text('اتجاه القبلة: ${qibla!.toStringAsFixed(0)}° من الشمال',
                style: const TextStyle(fontSize: 20)),
            const SizedBox(height: 8),
            const Text('أمسك الجهاز أفقياً، والسهم يشير للقبلة'),
          ]),
        );
      },
    );
  }
}