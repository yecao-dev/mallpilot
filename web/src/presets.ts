import type { TripForm } from './TripFormPanel'

/**
 * Three ready-made trips so anyone opening the demo link can try it without typing or an API key.
 * Hours are for the demo date (2026-12-12); see stores.csv.
 */
export const PRESETS: { name: string; note: string; form: TripForm }[] = [
  {
    name: '70 minutes: headphones, then food',
    note: 'The main demo. Expect Apple → Cheesecake Factory with about 8 minutes to spare.',
    form: {
      startNode: 'F1-ENTRANCE-A', startTime: '14:00', deadline: '15:10', keepOrder: true,
      mode: 'PLAN_AHEAD', conservative: false,
      needs: [
        { group: 'electronics', candidates: ['S01', 'S06'], dwellMin: 20 },
        { group: 'food', candidates: ['S02', 'S08'], dwellMin: 35 },
      ],
    },
  },
  {
    name: 'Not enough time',
    note: 'Same trip but you must leave by 14:45. Every stop fits its opening hours, you are just late.',
    form: {
      startNode: 'F1-ENTRANCE-A', startTime: '14:00', deadline: '14:45', keepOrder: true,
      mode: 'PLAN_AHEAD', conservative: false,
      needs: [
        { group: 'electronics', candidates: ['S01', 'S06'], dwellMin: 20 },
        { group: 'food', candidates: ['S02', 'S08'], dwellMin: 35 },
      ],
    },
  },
  {
    name: "Can't finish before closing",
    note: 'Zara, then Verizon, starting 19:15. Each fits alone, but in this order Verizon closes (20:00) before you are done.',
    form: {
      startNode: 'F1-ENTRANCE-A', startTime: '19:15', deadline: '21:00', keepOrder: true,
      mode: 'PLAN_AHEAD', conservative: false,
      needs: [
        { group: 'clothing', candidates: ['S05'], dwellMin: 30 },
        { group: 'electronics', candidates: ['S06'], dwellMin: 15 },
      ],
    },
  },
]
