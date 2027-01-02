export type NotifyHandler = (message: string) => void;

export interface NotifierConfig {
  warning?: NotifyHandler;
  error?: NotifyHandler;
}

let notifierConfig: NotifierConfig = {};

/** 由应用入口注册 UI 层轻提示实现，保持 core 层零 UI 框架依赖。 */
export function configureNotifier(config: NotifierConfig): void {
  notifierConfig = config;
}

export function notifyWarning(message: string): void {
  notifierConfig.warning?.(message);
}

export function notifyError(message: string): void {
  notifierConfig.error?.(message);
}
