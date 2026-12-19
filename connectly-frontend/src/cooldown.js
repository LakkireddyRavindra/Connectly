export function remainingTime(retryAt, now) {
  const seconds = Math.ceil((Date.parse(retryAt) - now) / 1000);
  if (!(seconds > 0)) return "";
  return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
    .map((part) => String(part).padStart(2, "0"))
    .join(":");
}
