// Port of data/ProtocolRepository.kt — loads the bundled kruse_v1 pack.
import { LocalDate } from '../core/joda';
import {
  ApprovalStatus,
  EvidenceClass,
  type ProtocolRule,
} from '../core/models';

export async function loadKruseV1(): Promise<ProtocolRule[]> {
  try {
    const response = await fetch(`${import.meta.env.BASE_URL}protocol/kruse_v1.json`);
    if (!response.ok) return [];
    const root = await response.json();
    const packVersion: string = root['packVersion'];
    const source: string = root['sourceBundle'] || 'Attached protocol briefing';
    const rules = root['rules'];
    if (!Array.isArray(rules)) return [];
    return rules.map((value: Record<string, unknown>) => {
      const optStr = (k: string) => {
        const v = value[k];
        return typeof v === 'string' && v.length > 0 ? v : null;
      };
      const optNonNull = (k: string) => {
        const v = optStr(k);
        return v !== null && v !== 'null' ? v : null;
      };
      const strArr = (k: string): string[] =>
        Array.isArray(value[k]) ? (value[k] as unknown[]).map(String) : [];
      return {
        id: String(value['id']),
        packVersion,
        title: String(value['title']),
        triggerDescription: String(value['trigger']),
        actionDescription: String(value['action']),
        exactTimingOrQuantity: optStr('exactTimingOrQuantity'),
        context: optStr('context'),
        sources: strArr('sources').length > 0 ? strArr('sources') : [source],
        evidenceClass: value['evidenceClass'] as EvidenceClass,
        contraindications: strArr('contraindications'),
        scientificStatus: value['scientificStatus'] as ApprovalStatus,
        clinicalSafetyStatus: value['clinicalSafetyStatus'] as ApprovalStatus,
        legalStatus: value['legalStatus'] as ApprovalStatus,
        reviewer: optNonNull('reviewer'),
        approvalDate: optNonNull('approvalDate') ? LocalDate.parse(optNonNull('approvalDate')!) : null,
        publicEnabled: value['publicEnabled'] === true,
      };
    });
  } catch {
    return [];
  }
}
