# Preemptive EDF Scheduled Chicken Farm Simulation

Java ile geliştirilmiş, **Preemptive Earliest Deadline First (EDF)** gerçek zamanlı zamanlama algoritmasını ve eşzamanlılık (concurrency) prensiplerini görsel bir arayüz (Swing GUI) üzerinden simüle eden çok iş parçacıklı (multithreaded) bir sistem simülasyonu.

## Proje Amacı
Bu proje, gerçek zamanlı sistemlerde (Real-Time Systems) görev zamanlaması, paylaşımlı kaynak yönetimi ve iş parçacığı senkronizasyonu (thread synchronization) kavramlarını pratik bir senaryo üzerinde modellemek amacıyla geliştirilmiştir. Sistem, farklı öncelik ve son teslim tarihlerine (deadline) sahip görevleri dinamik olarak kesintiye uğratarak (preemption) en acil göreve öncelik verir.

## Öne Çıkan Özellikler
- **Preemptive EDF Zamanlayıcı:** Görevlerin son teslim tarihlerine (deadline) göre dinamik olarak önceliklendirilmesi ve daha acil bir görev geldiğinde mevcut işlemin kesintiye uğratılması.
- **Eşzamanlılık & Kritik Bölge (Critical Section) Yönetimi:** Paylaşımlı kaynaklara erişimde veri tutarlılığını sağlamak için thread senkronizasyonu ve kilit mekanizmaları.
- **Gerçek Zamanlı Görsel Arayüz (Java Swing):** Sistem durumunu, aktif görevleri ve kaynak doluluk oranlarını anlık olarak gösteren orantılı ilerleme çubukları (progress bars).
- **Veri Seti Karşılaştırma & Raporlama:** Farklı iş yükü senaryolarını (Dataset 1 ve Dataset 2) test etme ve performans çıktılarının analizine olanak tanıyan yapı.

## Kullanılan Teknolojiler
- **Dil:** Java (JDK 21 / Eclipse Temurin)
- **Arayüz (GUI):** Java Swing
- **Kavramlar:** Multithreading, Preemptive Scheduling (EDF), Thread Synchronization, Critical Section

## Ekran Görüntüsü
<img width="1919" height="1079" alt="Ekran görüntüsü 2026-12-08 192440" src="https://github.com/user-attachments/assets/f6616f79-6d90-42f6-b8ab-9ab28a5f2c33" />
<img width="1919" height="1079" alt="Ekran görüntüsü 2026-12-08 192452" src="https://github.com/user-attachments/assets/bdbbe03b-78e0-47c7-a74d-97de2acf8165" />



## Kurulum ve Çalıştırma

Projeyi yerel bilgisayarınızda çalıştırmak için **JDK 21** (veya uyumlu bir sürüm) kurulu olmalıdır.

1. Depoyu klonlayın veya dosyaları indirin:
   ```bash
   git clone [https://github.com/KULLANICI_ADIN/preemptive-edf-simulation.git](https://github.com/emreavan00-cell/preemptive-edf-simulation.git)
   cd preemptive-edf-simulation
