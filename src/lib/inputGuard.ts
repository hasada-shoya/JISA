const uuidPattern = /\b[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\b/giu;

const prohibitedPatterns: RegExp[] = [
  /\b\d{12}\b/u,
  /マイナンバー/u,
  /個人番号/u,
  /password/iu,
  /パスワード/u,
  /認証情報/u,
  /api[-_ ]?key/iu,
  /秘密鍵/u
];

export function hasProhibitedInput(inquiryText: string): boolean {
  const inquiryWithoutUuid = inquiryText.replace(uuidPattern, " ");
  return prohibitedPatterns.some((pattern) => pattern.test(inquiryWithoutUuid));
}
