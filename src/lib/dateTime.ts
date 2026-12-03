const JST_TIME_ZONE = "Asia/Tokyo";
const TIME_ZONE_SUFFIX_PATTERN = /(?:Z|[+-]\d{2}:?\d{2})$/i;

export function formatDateTimeInJst(value: string): string {
  const trimmedValue = value.trim();
  if (trimmedValue === "") {
    return "-";
  }

  const normalizedValue = TIME_ZONE_SUFFIX_PATTERN.test(trimmedValue)
    ? trimmedValue
    : `${trimmedValue}Z`;
  const date = new Date(normalizedValue);
  if (Number.isNaN(date.getTime())) {
    return value;
  }

  return date.toLocaleString("ja-JP", { timeZone: JST_TIME_ZONE });
}