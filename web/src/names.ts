// Display names that are derived from node ids, so the CSV files stay the only place that lists the map.

const SPELLING: Record<string, string> = { Macys: "Macy's" }

/** "CENTER_COURT" -> "Center Court". */
function titleCase(code: string): string {
  const words = code.split('_').map((w) => w.charAt(0) + w.slice(1).toLowerCase()).join(' ')
  return SPELLING[words] ?? words
}

/** "F1-ENTRANCE-WEST" -> "West entrance"; a one-letter code such as "F1-ENTRANCE-A" -> "Entrance A". */
export function entranceName(id: string): string {
  const code = id.slice(id.indexOf('ENTRANCE-') + 'ENTRANCE-'.length)
  return code.length === 1 ? `Entrance ${code}` : `${titleCase(code)} entrance`
}

/** "F1-LM-MACYS" -> "Macy's". */
export function landmarkName(id: string): string {
  return titleCase(id.slice(id.indexOf('LM-') + 'LM-'.length))
}
