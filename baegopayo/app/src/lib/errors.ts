export class LocationDeniedError extends Error {
  constructor() {
    super('위치 권한이 필요해요');
    this.name = 'LocationDeniedError';
  }
}
