# Demo

> Scopul si planul sunt in [README.md](../README.md), arhitectura in [architecture.md](architecture.md), iar contractul API in [api.md](api.md).

## 1. Pornire aplicatie

Prerechizite: JDK 17, Node `^22.18.0` sau `>=24.12.0`, cheie Tranzy.

**Backend** (`http://localhost:8080`). Creeaza `backend/.env` cu `TRANZY_API_KEY=<cheia_ta>`, apoi:

```powershell
cd backend
.\gradlew.bat bootRun
```

Pe macOS/Linux: `cd backend && ./gradlew bootRun`.

Verificare ca backend-ul a pornit si baza SQLite raspunde:

```powershell
curl.exe http://localhost:8080/api/health
# {"status":"UP","database":"UP"}
```

**Frontend** (de obicei `http://localhost:5173`):

```powershell
cd frontend
npm install
npm run dev
```

## 2. Date de test stabile

**Scenariu:** studentul din grupa 231 (subgrupa 231/1) locuieste in Complexul Studentesc Hasdeu. **Marti** are cursul de **Limbaje formale si tehnici de compilare** la **12:00**, sala **C335**, **FSEGA**. Pleaca la **11:30**, merge 4 minute pana la statie, ia autobuzul **24B** la 11:34 si ajunge la **11:51**, cu 9 minute inainte.

Datele mock ale ecranelor sunt in `frontend/src/data/demoData.ts`. Orarul este un subset din `backend/src/main/resources/seed/schedule-seed.json`.

| Loc | Latitudine | Longitudine |
|---|---|---|
| Complexul Studentesc Hasdeu (plecare) | 46.7647 | 23.5762 |
| Cladirea Centrala UBB | 46.7675278 | 23.5913333 |
| Cladirea Avram Iancu | 46.7664167 | 23.5896944 |
| Cladirea FSEGA | 46.7732500 | 23.6216111 |
| Facultatea Dimitrie Cantemir | 46.7749167 | 23.6211389 |
| Cladirea Mathematica | 46.7764444 | 23.5950833 |
| Facultatea de Drept | 46.7690000 | 23.6004167 |

Cladirile sunt cele din `BuildingSeeder`. Id-urile 1 (Centrala) pana la 6 (Drept) sunt valabile pe o baza SQLite noua, in ordinea tabelului.

## 3. Pasii demo-ului

1. **`/design-system`:** prezinta componentele (`AppButton`, `AppCard`, `AppChip`, `AppBadge`, `AppSegmented`, `BottomNav`) si tema.
2. **`/schedule`:** selecteaza **Marti** si arata cursul LFTC, 12:00 - 14:00, C335, Cladirea FSEGA. Filtrul `S1` / `S2` schimba doar orele alternative.
3. **`/transit`:** arata cardul de ruta spre cursul de la 12:00 (11:30 pe jos, 11:34 autobuz 24B, 11:51 sosire) si filtreaza sosirile dupa linie.
4. **API-ul din backend:**

```powershell
# Cladirile UBB (6, cu coordonate)
curl.exe http://localhost:8080/api/buildings

# Ruta Hasdeu -> FSEGA (id 3)
curl.exe "http://localhost:8080/api/buildings/3/route?fromLat=46.7647&fromLon=23.5762"

# Vehicule live
curl.exe "http://localhost:8080/api/transit/vehicles?activeOnly=true"
```

Frontend-ul foloseste inca datele mock din `demoData.ts` si nu apeleaza backend-ul. Endpoint-ul de orar urmeaza. Liniile si timpii din `/transit` sunt ilustrativi, iar rutele si vehiculele din API depind de Tranzy live, deci rezultatele difera de la o rulare la alta.
