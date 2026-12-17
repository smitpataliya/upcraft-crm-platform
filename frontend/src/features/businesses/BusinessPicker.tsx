import { useEffect, useState, type ChangeEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { useBusinessesQuery } from '@/features/businesses/useBusinesses';
import { cn } from '@/lib/utils';

const BUSINESS_PICKER_PAGE_SIZE = 50;
const BUSINESS_PICKER_SEARCH_DEBOUNCE_MS = 300;

/**
 * Remembers the business the user picked, so it stays selectable after a new search
 * no longer lists it.
 */
interface SelectedBusinessOption {
  id: string;
  name: string;
}

/**
 * Props for BusinessPicker.
 */
export interface BusinessPickerProps {
  id?: string;
  value: string;
  onChange: (businessId: string) => void;
  /** When true only active businesses are listed (use it when choosing a parent for a new contact). */
  activeOnly: boolean;
  emptyOptionLabel: string;
  selectAriaLabel?: string;
  'aria-invalid'?: boolean;
  'aria-describedby'?: string;
  className?: string;
  selectClassName?: string;
}

/**
 * Search-as-you-type business chooser made of a debounced search box and a native select.
 * Each search asks the server for at most one page of matches (GET /api/v1/businesses with `q`),
 * so a workspace with thousands of businesses never loads them all and none become unreachable.
 * The chosen business stays listed while the search text changes. Requires BUSINESSES read:
 * render it only for users who have that access.
 */
export function BusinessPicker({
  id,
  value,
  onChange,
  activeOnly,
  emptyOptionLabel,
  selectAriaLabel,
  'aria-invalid': ariaInvalid,
  'aria-describedby': ariaDescribedBy,
  className,
  selectClassName,
}: BusinessPickerProps) {
  const { t: translate } = useTranslation();
  const [searchText, setSearchText] = useState('');
  const [debouncedSearchText, setDebouncedSearchText] = useState('');
  const [selectedBusinessOption, setSelectedBusinessOption] =
    useState<SelectedBusinessOption | null>(null);

  useEffect(() => {
    const timerHandle = setTimeout(() => {
      setDebouncedSearchText(searchText.trim());
    }, BUSINESS_PICKER_SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timerHandle);
  }, [searchText]);

  const businessesQuery = useBusinessesQuery({
    searchText: debouncedSearchText || undefined,
    active: activeOnly ? true : undefined,
    page: 0,
    size: BUSINESS_PICKER_PAGE_SIZE,
    sortBy: 'name',
    sortDirection: 'asc',
  });

  const matchingBusinesses = businessesQuery.data?.content ?? [];
  const totalMatches = businessesQuery.data?.totalElements ?? 0;
  const isSelectionListed = matchingBusinesses.some((business) => business.id === value);
  const pinnedSelection =
    value && !isSelectionListed && selectedBusinessOption?.id === value
      ? selectedBusinessOption
      : null;

  /**
   * Records the chosen business (so it survives later searches) and reports its id to the parent.
   */
  function handleSelectionChange(event: ChangeEvent<HTMLSelectElement>): void {
    const nextBusinessId = event.target.value;
    const chosenBusiness = matchingBusinesses.find((business) => business.id === nextBusinessId);
    setSelectedBusinessOption(
      chosenBusiness ? { id: chosenBusiness.id, name: chosenBusiness.name } : null,
    );
    onChange(nextBusinessId);
  }

  return (
    <div className={cn('space-y-2', className)}>
      <Input
        type="search"
        value={searchText}
        onChange={(event) => setSearchText(event.target.value)}
        placeholder={translate('businessPicker.searchPlaceholder')}
        aria-label={translate('businessPicker.searchLabel')}
      />
      <NativeSelect
        id={id}
        aria-label={selectAriaLabel}
        aria-invalid={ariaInvalid}
        aria-describedby={ariaDescribedBy}
        aria-busy={businessesQuery.isLoading}
        value={value}
        onChange={handleSelectionChange}
        className={selectClassName}
      >
        <option value="">{emptyOptionLabel}</option>
        {pinnedSelection ? (
          <option key={pinnedSelection.id} value={pinnedSelection.id}>
            {pinnedSelection.name}
          </option>
        ) : null}
        {matchingBusinesses.map((business) => (
          <option key={business.id} value={business.id}>
            {business.name}
          </option>
        ))}
      </NativeSelect>
      {businessesQuery.error ? (
        <p role="alert" className="text-xs font-medium text-destructive">
          {translate('businessPicker.loadFailed')}
        </p>
      ) : null}
      {totalMatches > matchingBusinesses.length ? (
        <p className="text-xs text-muted-foreground">
          {translate('businessPicker.moreResults', { count: matchingBusinesses.length })}
        </p>
      ) : null}
    </div>
  );
}
