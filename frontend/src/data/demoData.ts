// Date de test stabile pentru demo (CGU-19).
// Sursa de adevar: docs/demo.md. Cladirile si coordonatele trebuie sa fie
// identice cu backend/.../buildings/seed/BuildingSeeder.java.
// Orarul este un subset real din backend/src/main/resources/seed/schedule-seed.json
// (grupa 231, subgrupa 231/1), fara diacritice si doar pentru cladiri cu coordonate.

export type EventType = 'course' | 'seminar' | 'lab'
export type Frequency = 'all' | 'week1' | 'week2'

export interface ClassEvent {
  id: number
  day: string
  time: string
  type: EventType
  typeLabel: string
  subject: string
  room: string
  building: string // numele din BuildingSeeder
  teacher: string
  frequency: Frequency
}

export interface DemoBuilding {
  code: string
  name: string
  latitude: number
  longitude: number
}

// Identic cu BuildingSeeder (ordinea de inserare = id 1..6 pe o baza noua)
export const DEMO_BUILDINGS: DemoBuilding[] = [
  { code: 'CENTRAL', name: 'Cladirea Centrala UBB', latitude: 46.7675278, longitude: 23.5913333 },
  { code: 'AVRAM_IANCU', name: 'Cladirea Avram Iancu', latitude: 46.7664167, longitude: 23.5896944 },
  { code: 'FSEGA', name: 'Cladirea FSEGA', latitude: 46.77325, longitude: 23.6216111 },
  { code: 'DIMITRIE_CANTEMIR', name: 'Facultatea Dimitrie Cantemir', latitude: 46.7749167, longitude: 23.6211389 },
  { code: 'MATHEMATICA', name: 'Cladirea Mathematica', latitude: 46.7764444, longitude: 23.5950833 },
  { code: 'DREPT', name: 'Facultatea de Drept', latitude: 46.769, longitude: 23.6004167 },
]

// Puncte de plecare folosite in demo.
// Complexul Studentesc Hasdeu (zona Camine Hasdeu, Str. B. P. Hasdeu).
export const DEMO_ORIGINS = {
  hasdeu: { name: 'Complexul Studentesc Hasdeu', latitude: 46.7647, longitude: 23.5762 },
  piataUnirii: { name: 'Piata Unirii', latitude: 46.7694, longitude: 23.5899 },
}

export const DEMO_GROUP = {
  group: '231',
  subgroup: '231/1',
  label: 'Orar • Grupa 231',
  specialization: 'Informatica Romana • Anul 3',
}

// Momentul de demo: Marti, cursul de la ora 12:00 la FSEGA, plecare din caminul Hasdeu.
export const DEMO_NEXT_CLASS = {
  day: 'Marti',
  start: '12:00',
  label: 'Curs • C335, Cladirea FSEGA (12:00)',
  building: 'FSEGA',
  origin: 'hasdeu' as const,
  // Cronologia din TransitWireframeView: 11:30 plecare, 11:34 autobuz 24B, 11:51 sosire.
}

export const demoClasses: ClassEvent[] = [
  // Luni
  { id: 1, day: 'Luni', time: '08:00 - 10:00', type: 'seminar', typeLabel: 'Seminar', subject: 'Limbaje formale si tehnici de compilare', room: '7/I', building: 'Cladirea Centrala UBB', teacher: 'Drd. POP Ioan Daniel', frequency: 'all' },
  { id: 2, day: 'Luni', time: '14:00 - 16:00', type: 'lab', typeLabel: 'Laborator', subject: 'Programare paralela si distribuita', room: 'MOS-S15', building: 'Cladirea Centrala UBB', teacher: 'Conf. NICULESCU Virginia', frequency: 'all' },
  { id: 3, day: 'Luni', time: '16:00 - 18:00', type: 'course', typeLabel: 'Curs', subject: 'Programare paralela si distribuita', room: '2/I', building: 'Cladirea Centrala UBB', teacher: 'Conf. NICULESCU Virginia', frequency: 'all' },
  { id: 4, day: 'Luni', time: '18:00 - 20:00', type: 'lab', typeLabel: 'Laborator', subject: 'Principiile implementarii orientate spre performanta', room: 'MOS-S16', building: 'Cladirea Centrala UBB', teacher: 'C.d.asociat MAJA Ovidiu', frequency: 'week1' },
  // Marti
  { id: 5, day: 'Marti', time: '08:00 - 10:00', type: 'lab', typeLabel: 'Laborator', subject: 'Arhitectura aplicatiilor cloud', room: 'L439', building: 'Cladirea FSEGA', teacher: 'C.d.asociat GABUDEAN Calin', frequency: 'week1' },
  { id: 6, day: 'Marti', time: '12:00 - 14:00', type: 'course', typeLabel: 'Curs', subject: 'Limbaje formale si tehnici de compilare', room: 'C335', building: 'Cladirea FSEGA', teacher: 'Lect. LUPSA Dana', frequency: 'all' },
  { id: 7, day: 'Marti', time: '14:00 - 16:00', type: 'lab', typeLabel: 'Laborator', subject: 'Limbaje formale si tehnici de compilare', room: 'L320', building: 'Cladirea FSEGA', teacher: 'Lect. LUPSA Dana', frequency: 'all' },
  // Miercuri
  { id: 8, day: 'Miercuri', time: '08:00 - 10:00', type: 'course', typeLabel: 'Curs', subject: 'Aplicatii ale geometriei in informatica', room: '6/II', building: 'Cladirea Centrala UBB', teacher: 'Conf. BLAGA Paul', frequency: 'all' },
  { id: 9, day: 'Miercuri', time: '14:00 - 16:00', type: 'lab', typeLabel: 'Laborator', subject: 'Programare pentru dispozitive mobile', room: 'L321', building: 'Cladirea FSEGA', teacher: 'Lect. LAZAR Ioan', frequency: 'week1' },
  { id: 10, day: 'Miercuri', time: '18:00 - 20:00', type: 'lab', typeLabel: 'Laborator', subject: 'Proiect de cercetare', room: 'L402', building: 'Cladirea FSEGA', teacher: 'Prof. CZIBULA Istvan', frequency: 'all' },
  // Joi
  { id: 11, day: 'Joi', time: '10:00 - 12:00', type: 'course', typeLabel: 'Curs', subject: 'Metode inteligente de rezolvare a problemelor', room: 'C335', building: 'Cladirea FSEGA', teacher: 'Prof. DIOSAN Laura', frequency: 'all' },
  { id: 12, day: 'Joi', time: '12:00 - 14:00', type: 'course', typeLabel: 'Curs', subject: 'Criptografie cu cheie publica', room: 'C335', building: 'Cladirea FSEGA', teacher: 'Prof. CRIVEI Septimiu', frequency: 'all' },
  { id: 13, day: 'Joi', time: '14:00 - 16:00', type: 'course', typeLabel: 'Curs', subject: 'Arhitectura aplicatiilor cloud', room: '2/I', building: 'Cladirea Centrala UBB', teacher: 'Lect. GREBLA Horea', frequency: 'all' },
  // Vineri
  { id: 14, day: 'Vineri', time: '10:00 - 12:00', type: 'course', typeLabel: 'Curs', subject: 'Calcul afectiv', room: 'C335', building: 'Cladirea FSEGA', teacher: 'Lect. BENTA Iulian', frequency: 'all' },
  { id: 15, day: 'Vineri', time: '14:00 - 16:00', type: 'course', typeLabel: 'Curs', subject: 'Programare pentru dispozitive mobile', room: 'C310', building: 'Cladirea FSEGA', teacher: 'Lect. LAZAR Ioan', frequency: 'all' },
  { id: 16, day: 'Vineri', time: '18:00 - 20:00', type: 'lab', typeLabel: 'Laborator', subject: 'Proiect colectiv', room: 'L404', building: 'Cladirea FSEGA', teacher: 'Echipa Proiect Colectiv', frequency: 'all' },
]

// Date ilustrative pentru wireframe; liniile reale vin din Tranzy.
export const demoLines = ['all', '24B', '25', '4']

export const demoBuses = [
  { line: '24B', dest: 'Spre Polus / Vivo', stop: 'Memorandumului Sud', eta: '3 min', isLive: true },
  { line: '25', dest: 'Spre Bucium (Manastur)', stop: 'Memorandumului Sud', eta: '7 min', isLive: true },
  { line: '4', dest: 'Spre Gara', stop: 'Piata Unirii', eta: '12 min', isLive: false },
]
