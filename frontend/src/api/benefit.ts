import { request } from '@/api/http'
import type { ApiResult, BenefitVO } from '@/types/api'

export function getMyBenefits(): Promise<ApiResult<BenefitVO[]>> {
  return request({
    url: '/benefit/mine',
    method: 'GET',
  })
}

export function getMyBenefitsOfActivity(activityId: number): Promise<ApiResult<BenefitVO[]>> {
  return request({
    url: `/benefit/mine/activity/${activityId}`,
    method: 'GET',
  })
}
