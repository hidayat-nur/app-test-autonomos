# TODO — Fase 2 Agen Layar (checklist eksekusi; detail di `tasks/plan.md`)

## Fondasi (paralel aman)
- [x] T1 domain/agent: AgentAction, AgentResponseParser, AgentGuard, ScreenDigest + ≥20 unit test
- [ ] T2 DeepSeekClient + AgentPrompt + AgentRequestBuilder + BuildConfig key (local.properties)
- [ ] T5 DeviceProfile (DataStore) + layar Izin "Profil daftar akun" + kartu izin SMS

## Login AI
- [ ] T3 Observation (digest + screenshot API≥30) + ScreenAgent loop + AgentLoopPolicy test
- [ ] T4 LoginStep → agen; Room v3 agent_steps + migrasi + schema 3.json; Riwayat "AI n langkah · ≈Rp"
- [ ] CHECKPOINT 2 (A71): OREBITRA & Platinum via agen; Liqaa regresi 0 API

## Daftar otomatis
- [ ] T6 OtpSmsReceiver + wait_otp + test ekstraksi kode
- [ ] T7 RegisterStep + ChooseGoogleAccount (scope gms) + wiring InstallStep
- [ ] T8 generatedCredentials tersimpan + "Lihat login" + pakai ulang hari berikutnya

## Penutup
- [ ] T9 uji A71 (daftar uji di `tasks/uji-hp.md` §Fase 2) + perbaikan
- [ ] CHECKPOINT 3 owner: hasil + biaya/app
- [ ] T10 review 5 sumbu, lint, SPEC.md §F3, memori handoff
