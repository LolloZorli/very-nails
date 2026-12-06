export function canUseFreeTreatment(user) {
  return typeof user.freeEligible === 'boolean' ? user.freeEligible : user.stamps >= user.goal
}
