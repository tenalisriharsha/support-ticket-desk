export function formatCountdown(isoDueDate: string, now: Date = new Date()): string {
  const diffSeconds = Math.round((new Date(isoDueDate).getTime() - now.getTime()) / 1000);
  const overdue = diffSeconds < 0;
  const absSeconds = Math.abs(diffSeconds);

  const diffMinutes = Math.round(absSeconds / 60);
  let label: string;
  if (diffMinutes < 60) {
    label = `${diffMinutes}m`;
  } else {
    const diffHours = Math.round(diffMinutes / 60);
    if (diffHours < 24) {
      label = `${diffHours}h`;
    } else {
      label = `${Math.round(diffHours / 24)}d`;
    }
  }

  return overdue ? `${label} overdue` : `due in ${label}`;
}
