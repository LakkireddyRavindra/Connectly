export function mergeMessages(previous, items) {
  const byId = new Map(previous.map((m) => [m.id, m]));
  for (const m of items) byId.set(m.id, { ...byId.get(m.id), ...m });
  return [...byId.values()].sort((a, b) => a.id - b.id);
}
