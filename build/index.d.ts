export type KeyDescription = {
    curve: 'P-256';
    publicKey: string;
    hardware: boolean;
    securityLevel: 'strongbox' | 'tee' | 'hardware' | 'secure-enclave' | 'software';
    userPresence?: boolean;
};
export type FasciaKeyErrorCode = 'no_key' | 'unknown_key' | 'no_device_lock' | 'key_invalidated' | 'unlock_cancelled' | 'unlock_locked_out' | 'unlock_unavailable' | 'unlock_failed' | 'sign_failed' | 'key_failed';
export type AgentSlot = 'agent' | `agent:${string}`;
export type WhichKey = 'device' | AgentSlot;
export type FasciaKey = {
    create(which: WhichKey, userPresence: boolean): Promise<KeyDescription>;
    describe(which: WhichKey): Promise<KeyDescription>;
    exists(which: WhichKey): Promise<boolean>;
    delete(which: WhichKey): Promise<void>;
    sign(which: WhichKey, data: string, reason: string, title?: string): Promise<string>;
};
export declare const DEFAULT_TITLES: {
    readonly device: "Use your passport";
    readonly agent: "Use the community’s key";
};
declare const FasciaKey: FasciaKey | null;
export default FasciaKey;
